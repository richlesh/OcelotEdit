/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import javax.swing.SwingUtilities;
import java.util.function.BiConsumer;

/** Runs slow work, such as a download, off the event thread and reports on the event thread. */
public final class Background {

    private Background() {}

    public interface Task<T> {
        T call() throws Exception;
    }

    /**
     * Runs {@code task} on a thread of its own. {@code done} gets the result, or null and a message for the
     * user if the task failed, and always runs on the event thread. Tests set {@link PluginJob#synchronous}
     * to run everything at once on the calling thread.
     */
    public static <T> void run(Task<T> task, BiConsumer<T, String> done) {
        Runnable body = () -> {
            T result = null;
            String error = null;
            try {
                result = task.call();
            } catch (PluginException e) {
                error = e.getMessage();
            } catch (Exception | Error e) {
                error = "Something went wrong: " + e;
            }
            T r = result;
            String err = error;
            if (PluginJob.synchronous) done.accept(r, err);
            else SwingUtilities.invokeLater(() -> done.accept(r, err));
        };
        if (PluginJob.synchronous) {
            body.run();
        } else {
            Thread t = new Thread(body, "OcelotEdit-download");
            t.setDaemon(true);
            t.start();
        }
    }
}
