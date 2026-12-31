/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import com.glowingcat.ocelotedit.FileKind;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Dimension2D;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The preview pane: a picture, drawing or page that can be zoomed, with a toolbar for zoom and page,
 * a line about the file, and a message when there is nothing to show. Everything slow happens on a
 * background thread, and a result that arrives after the user has moved on is thrown away. A few recent
 * previews are kept, so going back to a file does not load it again.
 */
public final class PreviewPanel extends JPanel {

    /** Asks for a PDF's password. Returns null if the user gives up. */
    public interface PasswordPrompt {
        String ask(String fileName, boolean wrongPassword);
    }

    /** Gives the bytes to show. Called on the background thread. */
    public interface Source {
        byte[] bytes() throws IOException;
    }

    /** What is being shown, so the same thing is not loaded twice: {@code owner} is the file, {@code version} changes as it is edited. */
    public record Key(Object owner, long version) { }

    /** A preview that has been loaded. */
    private static final class Entry {
        final Content content;
        final Supplier<String> info;

        Entry(Content content, Supplier<String> info) {
            this.content = content;
            this.info = info;
        }
    }

    /** Why nothing could be loaded: shown as a message, or over the last good picture. */
    private record Failure(String message) { }

    private static final int CACHED = 4;

    private final PasswordPrompt passwordPrompt;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OcelotEdit-preview");
        t.setDaemon(true);
        return t;
    });
    private final AtomicLong generation = new AtomicLong();
    private final Map<Key, Entry> cache = new LinkedHashMap<>(8, 0.75f, true);

    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final JLabel message = new JLabel("", SwingConstants.CENTER);
    private final JLabel banner = new JLabel();
    private final JLabel info = new JLabel(" ");
    private final ZoomPane zoom = new ZoomPane();
    private final JButton fit = button("Fit", "Fit the whole picture in the window");
    private final JButton actual = button("100%", "Show at actual size");
    private final JButton zoomOut = button("\u2212", "Zoom out");
    private final JButton zoomIn = button("+", "Zoom in");
    private final JLabel zoomLabel = new JLabel("100%", SwingConstants.CENTER);
    private final JButton previous = button("\u25C0", "Previous page");
    private final JButton next = button("\u25B6", "Next page");
    private final JLabel pageLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JPanel pageControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));

    private Key currentKey;
    private Entry current;
    private boolean disposed;

    public PreviewPanel(PasswordPrompt passwordPrompt) {
        super(new BorderLayout());
        this.passwordPrompt = passwordPrompt;

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 3));
        zoomLabel.setPreferredSize(new Dimension(48, 22));
        zoomLabel.setToolTipText("Zoom");
        toolbar.add(fit);
        toolbar.add(actual);
        toolbar.add(zoomOut);
        toolbar.add(zoomLabel);
        toolbar.add(zoomIn);
        pageControls.setOpaque(false);
        pageLabel.setPreferredSize(new Dimension(90, 22));
        pageControls.add(previous);
        pageControls.add(pageLabel);
        pageControls.add(next);
        toolbar.add(pageControls);
        toolbar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Separator.foreground")));

        message.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        message.setVerticalAlignment(SwingConstants.CENTER);
        banner.setOpaque(true);
        banner.setBackground(new Color(0xFFE08A));
        banner.setForeground(new Color(0x333333));
        banner.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        banner.setVisible(false);

        JScrollPane scroll = new JScrollPane(zoom);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        JPanel content = new JPanel(new BorderLayout());
        content.add(banner, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        center.add(message, "message");
        center.add(content, "content");

        info.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        info.setFont(info.getFont().deriveFont(Font.PLAIN, 11f));
        info.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UIManager.getColor("Separator.foreground")),
                BorderFactory.createEmptyBorder(3, 8, 3, 8)));

        add(toolbar, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(info, BorderLayout.SOUTH);

        fit.addActionListener(e -> zoom.zoomFit());
        actual.addActionListener(e -> zoom.zoomActual());
        zoomOut.addActionListener(e -> zoom.zoomOut());
        zoomIn.addActionListener(e -> zoom.zoomIn());
        previous.addActionListener(e -> goToPage(page() - 1));
        next.addActionListener(e -> goToPage(page() + 1));
        zoom.onZoomChanged(this::updateControls);
        showMessage("");
    }

    private static JButton button(String text, String tip) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.setMargin(new Insets(1, 6, 1, 6));
        b.setFocusable(false);
        return b;
    }

    // ================================================================ showing

    /** Shows a message and nothing else, and stops anything that was loading. */
    public void showMessage(String text) {
        generation.incrementAndGet();
        currentKey = null;
        current = null;
        zoom.setContent(null);
        banner.setVisible(false);
        displayMessage(text);
        info.setText(" ");
        updateControls();
    }

    private void displayMessage(String text) {
        message.setText("<html><div style='text-align:center; width:260px'>" + escape(text) + "</div></html>");
        cards.show(center, "message");
    }

    /**
     * Shows a file. Nothing happens if it is already showing; a loaded preview is reused; otherwise the bytes
     * are fetched and decoded in the background. For an edit of the file being shown the old picture stays
     * until the new one is ready, and stays under a warning if the new bytes cannot be shown.
     *
     * @param ghostscriptPath where Ghostscript is, or blank to look for it
     */
    public void show(Key key, FileKind kind, String name, Source source, String ghostscriptPath) {
        if (disposed) return;
        if (key.equals(currentKey) && current != null) return;
        long gen = generation.incrementAndGet();
        Entry cached = cache.get(key);
        if (cached != null) {
            display(key, cached);
            return;
        }
        boolean sameFile = currentKey != null && currentKey.owner() == key.owner();
        if (!sameFile) {
            zoom.setContent(null);
            current = null;
            currentKey = null;
            banner.setVisible(false);
            displayMessage("Loading...");
            info.setText(" ");
            updateControls();
        }
        worker.execute(() -> {
            Object result = load(kind, name, source, ghostscriptPath);
            SwingUtilities.invokeLater(() -> deliver(gen, key, result));
        });
    }

    private void deliver(long gen, Key key, Object result) {
        if (disposed || gen != generation.get()) {
            if (result instanceof Entry e) e.content.close(); // the user has moved on
            return;
        }
        if (result instanceof Failure f) {
            boolean sameFile = currentKey != null && currentKey.owner() == key.owner() && current != null;
            if (sameFile) {
                banner.setText(f.message());
                banner.setVisible(true);
            } else {
                displayMessage(f.message());
                info.setText(" ");
                updateControls();
            }
            return;
        }
        Entry entry = (Entry) result;
        cache.put(key, entry);
        while (cache.size() > CACHED) {
            Key eldest = cache.keySet().iterator().next();
            Entry gone = cache.remove(eldest);
            if (gone != entry && gone != current) gone.content.close();
        }
        display(key, entry);
    }

    private void display(Key key, Entry entry) {
        Entry old = current;
        current = entry;
        currentKey = key;
        banner.setVisible(false);
        zoom.setContent(entry.content);
        cards.show(center, "content");
        updateControls();
        // A preview that is no longer in the cache and no longer shown has nothing holding it
        if (old != null && old != entry && !cache.containsValue(old)) old.content.close();
    }

    /** Stops loading and lets go of every preview. The panel cannot be used afterwards. */
    public void dispose() {
        disposed = true;
        generation.incrementAndGet();
        for (Entry e : cache.values()) e.content.close();
        if (current != null && !cache.containsValue(current)) current.content.close();
        cache.clear();
        current = null;
        currentKey = null;
        worker.shutdown();
    }

    // ================================================================ loading, on the background thread

    private Object load(FileKind kind, String name, Source source, String ghostscriptPath) {
        try {
            byte[] bytes = source.bytes();
            switch (kind) {
                case RASTER_IMAGE: {
                    ImageLoader.Loaded l = ImageLoader.load(bytes);
                    StringBuilder text = new StringBuilder(String.format(Locale.US, "%,d \u00d7 %,d px \u00b7 %s \u00b7 %s",
                            l.width(), l.height(), l.format().toUpperCase(Locale.ROOT), Sizes.format(bytes.length)));
                    if (l.frames() > 1) text.append(String.format(Locale.US, " \u00b7 %d pictures in the file, one is shown", l.frames()));
                    if (l.reducedBy() > 1) text.append(" \u00b7 shown at 1/").append(l.reducedBy()).append(" size");
                    String line = text.toString();
                    return new Entry(new BitmapContent(l.image(), l.width(), l.height()), () -> line);
                }
                case SVG: {
                    SvgContent c = new SvgContent(SvgLoader.load(bytes));
                    String line = String.format(Locale.US, "SVG \u00b7 %s \u00d7 %s \u00b7 %s", trim(c.width()), trim(c.height()), Sizes.format(bytes.length));
                    return new Entry(c, () -> line);
                }
                case PDF:
                    return loadPdf(name, bytes);
                case POSTSCRIPT:
                    return loadPostScript(bytes, ghostscriptPath);
                default:
                    return new Failure("There is no preview for this kind of file.");
            }
        } catch (IOException e) {
            return new Failure(e.getMessage() == null ? "The file cannot be shown." : e.getMessage());
        } catch (RuntimeException | OutOfMemoryError e) {
            return new Failure("The file cannot be shown: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.US, "%.1f", v);
    }

    private Object loadPdf(String name, byte[] bytes) throws IOException {
        PdfFile pdf = null;
        String password = null;
        while (pdf == null) {
            try {
                pdf = PdfFile.open(bytes, password);
            } catch (PdfFile.PasswordRequiredException e) {
                String answer = askPassword(name, e.wrongPassword());
                if (answer == null) return new Failure("This PDF is protected by a password.");
                password = answer;
            }
        }
        PdfFile file = pdf;
        PageContent.Pages pages = new PageContent.Pages() {
            @Override public int count() { return file.pageCount(); }

            @Override
            public double[] size(int page) {
                PdfFile.PageSize s = file.pageSize(page);
                return new double[]{s.width(), s.height()};
            }

            @Override
            public java.awt.image.BufferedImage render(int page, double scale, BooleanSupplier cancelled) throws IOException {
                return file.render(page, scale);
            }

            @Override public void close() { file.close(); }
        };
        return pagedEntry(pages, "PDF", bytes.length);
    }

    private String askPassword(String name, boolean wrong) {
        String[] answer = new String[1];
        try {
            SwingUtilities.invokeAndWait(() -> answer[0] = passwordPrompt.ask(name, wrong));
        } catch (Exception e) {
            return null;
        }
        return answer[0];
    }

    private Object loadPostScript(byte[] bytes, String ghostscriptPath) {
        Optional<File> gs = Ghostscript.find(ghostscriptPath);
        if (gs.isEmpty()) return new Failure(Ghostscript.installHint());
        boolean eps = Ghostscript.isEps(bytes);
        int count = eps ? 1 : Ghostscript.dscPageCount(bytes);
        PageContent.Pages pages = new PageContent.Pages() {
            @Override public int count() { return count; }
            @Override public double[] size(int page) { return null; }

            @Override
            public java.awt.image.BufferedImage render(int page, double scale, BooleanSupplier cancelled) throws IOException {
                return Ghostscript.render(gs.get(), bytes, page + 1, scale * 72, eps, Ghostscript.TIMEOUT_MS, cancelled);
            }

            @Override public void close() { }
        };
        return pagedEntry(pages, eps ? "EPS" : "PostScript", bytes.length);
    }

    /** An entry for pages; its line of information follows the page that is shown. */
    private Entry pagedEntry(PageContent.Pages pages, String label, int size) {
        PageContent[] holder = new PageContent[1];
        PageContent content = new PageContent(pages, worker, () -> {
            zoom.contentChanged();
            updateControls();
        }, problem -> {
            banner.setText(problem);
            banner.setVisible(true);
        });
        holder[0] = content;
        Supplier<String> line = () -> {
            int count = pages.count();
            StringBuilder sb = new StringBuilder(label).append(" \u00b7 ");
            if (count >= 0) sb.append(count).append(count == 1 ? " page" : " pages");
            else sb.append("page ").append(content.page() + 1);
            sb.append(String.format(Locale.US, " \u00b7 %s \u00d7 %s pt", trim(content.width()), trim(content.height())));
            return sb.append(" \u00b7 ").append(Sizes.format(size)).toString();
        };
        return new Entry(content, line);
    }

    // ================================================================ pages and controls

    private PageContent pages() {
        return current != null && current.content instanceof PageContent p ? p : null;
    }

    private int page() {
        PageContent p = pages();
        return p == null ? 0 : p.page();
    }

    /** Shows page {@code index} (counting from 0) of the document, if there is such a page. */
    boolean goToPage(int index) {
        PageContent p = pages();
        if (p == null) return false;
        banner.setVisible(false);
        boolean moved = p.setPage(index);
        updateControls();
        return moved;
    }

    private void updateControls() {
        boolean has = current != null;
        for (JComponent c : new JComponent[]{fit, actual, zoomOut, zoomIn}) c.setEnabled(has);
        zoomLabel.setText(has ? Math.round(zoom.scale() * 100) + "%" : " ");
        PageContent p = pages();
        pageControls.setVisible(p != null);
        if (p != null) {
            int count = p.count();
            pageLabel.setText(count >= 0 ? "Page " + (p.page() + 1) + " of " + count : "Page " + (p.page() + 1));
            previous.setEnabled(p.page() > 0);
            next.setEnabled(count < 0 || p.page() + 1 < count);
        }
        if (has) info.setText(current.info.get());
        revalidate();
        repaint();
    }

    // ================================================================ state, for tests and accessibility

    /** True while a picture, drawing or page is loaded and shown. */
    public boolean hasContent() { return current != null; }

    /** The line of information under the picture. */
    public String infoText() { return info.getText(); }

    /** The message that replaces the picture, without markup. */
    public String messageText() { return message.getText().replaceAll("<[^>]*>", "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">"); }

    /** The warning over the last good picture, or an empty string. */
    public String bannerText() { return banner.isVisible() ? banner.getText() : ""; }

    /** The page being shown, counting from 1; 0 if this is not a document. */
    public int pageNumber() { return pages() == null ? 0 : pages().page() + 1; }

    /** How many pages, or -1 if not known. */
    public int pageCount() { return pages() == null ? 0 : pages().count(); }

    public double zoomScale() { return zoom.scale(); }

    /** Size of what is shown at 100%, or null if nothing is. */
    public Dimension2D contentSize() {
        return current == null ? null : new Dimension((int) Math.round(current.content.width()), (int) Math.round(current.content.height()));
    }

    ZoomPane zoomPane() { return zoom; }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
