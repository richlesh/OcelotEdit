/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import javax.swing.SwingUtilities;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One run of a plugin function on a background thread, with a way to cancel it. */
public final class PluginJob {

    /** What a run produced: the text, or null for no change, or an error message. */
    public record Outcome(String result, String error, boolean cancelled) { }

    /** The work to do; it should stop when the supplier says it was cancelled. */
    public interface Work {
        String run(BooleanSupplier cancelled) throws PluginException;
    }

    /** Tests set this to run the work on the calling thread and report at once. */
    public static boolean synchronous;

    private volatile boolean cancelled;

    private PluginJob() {}

    public void cancel() {
        cancelled = true;
    }

    /** Starts the work. {@code onDone} is called once, on the event thread. */
    public static PluginJob start(Work work, Consumer<Outcome> onDone) {
        PluginJob job = new PluginJob();
        Runnable body = () -> {
            Outcome outcome;
            try {
                String r = work.run(() -> job.cancelled);
                outcome = new Outcome(r, null, false);
            } catch (PluginException e) {
                outcome = job.cancelled ? new Outcome(null, null, true) : new Outcome(null, e.getMessage(), false);
            } catch (OutOfMemoryError e) {
                outcome = new Outcome(null, ScriptRunner.OUT_OF_MEMORY, false);
            } catch (RuntimeException | Error e) {
                outcome = new Outcome(null, "The plugin failed: " + e, false);
            }
            Outcome done = outcome;
            if (synchronous) onDone.accept(done);
            else SwingUtilities.invokeLater(() -> onDone.accept(done));
        };
        if (synchronous) {
            body.run();
        } else {
            Thread t = new Thread(body, "OcelotEdit-plugin");
            t.setDaemon(true);
            t.start();
        }
        return job;
    }
}
