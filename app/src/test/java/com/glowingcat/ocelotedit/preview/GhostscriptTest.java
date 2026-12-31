/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Optional;
import org.junit.Assume;
import org.junit.Test;

public class GhostscriptTest {

    private static final java.util.function.BooleanSupplier NEVER = () -> false;

    private static File gs() {
        Optional<File> found = Ghostscript.find(null);
        Assume.assumeTrue("Ghostscript is not installed", found.isPresent());
        return found.get();
    }

    private static byte[] ps(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** Two pages: a red square on the first, a blue one on the second. */
    private static final String TWO_PAGES = "%!PS-Adobe-3.0\n%%Pages: 2\n%%BoundingBox: 0 0 200 100\n%%EndComments\n"
            + "%%Page: 1 1\n1 0 0 setrgbcolor 20 20 60 60 rectfill showpage\n"
            + "%%Page: 2 2\n0 0 1 setrgbcolor 20 20 60 60 rectfill showpage\n%%EOF\n";

    @Test
    public void aConfiguredPathIsUsedOrNothingAtAll() throws Exception {
        File fake = File.createTempFile("fake-gs", ".sh");
        fake.deleteOnExit();
        assertTrue(fake.setExecutable(true));
        assertEquals(Optional.of(fake), Ghostscript.find(fake.getPath()));
        assertEquals(Optional.of(fake), Ghostscript.find("  " + fake.getPath() + "  "));
        assertEquals("a wrong configured path is not replaced by a search", Optional.empty(),
                Ghostscript.find(new File(fake.getParentFile(), "nope").getPath()));
        // Windows has no executable bit, so any file counts there
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            File notExecutable = File.createTempFile("plain", ".txt");
            notExecutable.deleteOnExit();
            notExecutable.setExecutable(false);
            assertEquals(Optional.empty(), Ghostscript.find(notExecutable.getPath()));
        }
    }

    @Test
    public void theInstallHintNamesTheOperatingSystemsWay() {
        String hint = Ghostscript.installHint();
        assertTrue(hint, hint.contains("Ghostscript"));
        assertTrue(hint, hint.contains("Settings"));
        assertTrue(hint, hint.contains("brew") || hint.contains("apt") || hint.contains("ghostscript.com"));
    }

    @Test
    public void pageCountsAndEpsAreReadFromTheComments() {
        assertEquals(2, Ghostscript.dscPageCount(ps(TWO_PAGES)));
        assertEquals(-1, Ghostscript.dscPageCount(ps("%!PS\n1 2 add\n")));
        assertEquals(-1, Ghostscript.dscPageCount(ps("%%Pages: (atend)\n")));
        assertTrue(Ghostscript.isEps(ps("%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 10 10\n")));
        assertFalse(Ghostscript.isEps(ps(TWO_PAGES)));
    }

    @Test
    public void pagesAreDrawnAtTheAskedResolution() throws Exception {
        File gs = gs();
        BufferedImage one = Ghostscript.render(gs, ps(TWO_PAGES), 1, 72, false, 20_000, NEVER);
        assertNotNull(one);
        // The default paper is not the bounding box, so only check that the red square is in the picture
        assertTrue(redCount(one, 0xFF0000) > 1000);
        BufferedImage two = Ghostscript.render(gs, ps(TWO_PAGES), 2, 72, false, 20_000, NEVER);
        assertNotNull(two);
        assertTrue(redCount(two, 0x0000FF) > 1000);
        assertEquals("no red on page 2", 0, redCount(two, 0xFF0000));
        BufferedImage big = Ghostscript.render(gs, ps(TWO_PAGES), 1, 144, false, 20_000, NEVER);
        assertEquals("twice the resolution, twice the width", one.getWidth() * 2, big.getWidth(), 2);
    }

    private static int redCount(BufferedImage img, int rgb) {
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) if ((img.getRGB(x, y) & 0xFFFFFF) == rgb) n++;
        }
        return n;
    }

    @Test
    public void aPageThatDoesNotExistGivesNullNotAnError() throws Exception {
        assertNull(Ghostscript.render(gs(), ps(TWO_PAGES), 3, 72, false, 20_000, NEVER));
    }

    @Test
    public void anEpsFileIsCroppedToItsBoundingBox() throws Exception {
        String eps = "%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 100 50\n%%EndComments\n1 0 0 setrgbcolor 0 0 100 50 rectfill showpage\n";
        BufferedImage img = Ghostscript.render(gs(), ps(eps), 1, 72, true, 20_000, NEVER);
        assertEquals(100, img.getWidth(), 2);
        assertEquals(50, img.getHeight(), 2);
    }

    @Test
    public void aBrokenFileIsAnErrorWithGhostscriptsMessage() throws Exception {
        try {
            Ghostscript.render(gs(), ps("%!PS\nthis is not (postscript\n"), 1, 72, false, 20_000, NEVER);
            fail("not PostScript");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().startsWith("Ghostscript could not draw the file"));
        }
    }

    @Test
    public void aProgramThatNeverEndsIsStoppedAtTheTimeLimit() throws Exception {
        File gs = gs();
        long start = System.nanoTime();
        try {
            Ghostscript.render(gs, ps("%!PS\n{ } loop\n"), 1, 72, false, 1500, NEVER);
            fail("an endless loop must be stopped");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("was stopped"));
        }
        assertTrue("stopped promptly", (System.nanoTime() - start) / 1_000_000 < 10_000);
    }

    @Test
    public void cancellingStopsTheProgram() throws Exception {
        File gs = gs();
        long start = System.nanoTime();
        int[] polls = {0};
        try {
            Ghostscript.render(gs, ps("%!PS\n{ } loop\n"), 1, 72, false, 60_000, () -> ++polls[0] > 5);
            fail("cancelled");
        } catch (IOException e) {
            assertEquals("Cancelled", e.getMessage());
        }
        assertTrue((System.nanoTime() - start) / 1_000_000 < 10_000);
    }

    @Test
    public void thePostScriptCannotWriteOrDeleteFiles() throws Exception {
        // Safe mode is what stops a PostScript file from damaging the computer: with it off, the same file writes and deletes
        File gs = gs();
        File victim = File.createTempFile("victim", ".txt");
        victim.deleteOnExit();
        Files.writeString(victim.toPath(), "keep me");
        File created = new File(victim.getParentFile(), "created-by-postscript-" + System.nanoTime() + ".txt");
        String malicious = "%!PS\n(" + created.getPath() + ") (w) file dup (written) writestring closefile\n"
                + "(" + victim.getPath() + ") deletefile\n"
                + "(" + victim.getPath() + ") (w) file dup (overwritten) writestring closefile\n"
                + "showpage\n";
        try {
            Ghostscript.render(gs, ps(malicious), 1, 72, false, 20_000, NEVER);
        } catch (IOException expected) {
            // Safe mode makes these operations fail, which Ghostscript reports as an error
        }
        assertFalse("no file was created", created.exists());
        assertEquals("the file was neither deleted nor changed", "keep me", Files.readString(victim.toPath()));
    }
}
