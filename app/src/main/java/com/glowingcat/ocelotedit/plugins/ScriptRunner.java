/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Runs a plugin's JavaScript function with Rhino. The script gets no access to Java: it cannot read or write
 * files, use the network or start programs, and it is stopped after a time limit or when the user cancels.
 * Each run uses a fresh scope, so nothing is kept from one run to the next.
 */
public final class ScriptRunner {

    /** How long a function may run. */
    public static final long TIMEOUT_MS = 10_000;

    /** The most text a plugin may return. */
    public static final int MAX_RESULT_CHARS = 64 * 1024 * 1024;

    private ScriptRunner() {}

    /** Thrown inside the script to stop it. It is an Error so that script code cannot catch it. */
    private static final class Stop extends Error {
        final String reason;

        Stop(String reason) {
            super(reason, null, false, false);
            this.reason = reason;
        }
    }

    /** Carries a PluginException out of the callback Rhino runs. */
    private static final class Failure extends RuntimeException {
        final PluginException error;

        Failure(PluginException error) {
            super(error.getMessage(), null, false, false);
            this.error = error;
        }
    }

    private static final class State {
        final BooleanSupplier cancelled;
        final long deadline;
        final String pluginName;

        State(BooleanSupplier cancelled, long timeoutMs, String pluginName) {
            this.cancelled = cancelled;
            this.deadline = System.nanoTime() + timeoutMs * 1_000_000L;
            this.pluginName = pluginName;
        }
    }

    private static final ContextFactory FACTORY = new ContextFactory() {
        @Override
        protected Context makeContext() {
            Context cx = super.makeContext();
            // The interpreter counts instructions, limits the stack depth, and makes no Java classes of its own
            cx.setInterpretedMode(true);
            cx.setLanguageVersion(Context.VERSION_ES6);
            cx.setInstructionObserverThreshold(10_000);
            cx.setMaximumInterpreterStackDepth(800);
            // No Java class is visible to scripts
            cx.setClassShutter(name -> false);
            return cx;
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            State s = (State) cx.getThreadLocal("state");
            if (s == null) return;
            if (s.cancelled.getAsBoolean()) throw new Stop("Cancelled");
            if (System.nanoTime() > s.deadline) throw new Stop("The plugin ran for more than " + TIMEOUT_MS / 1000 + " seconds and was stopped.");
        }
    };

    /**
     * Calls {@code function(text, options, context)} from the plugin's script.
     *
     * @return the text the function returned, or null if it returned nothing
     * @throws PluginException with a message for the user if the script is wrong, fails, or is stopped
     */
    public static String run(PluginPackage pkg, PluginManifest manifest, String function, String text,
                             Map<String, Object> options, Map<String, Object> context,
                             BooleanSupplier cancelled) throws PluginException {
        return run(pkg, manifest, function, text, options, context, cancelled, TIMEOUT_MS);
    }

    static String run(PluginPackage pkg, PluginManifest manifest, String function, String text,
                      Map<String, Object> options, Map<String, Object> context,
                      BooleanSupplier cancelled, long timeoutMs) throws PluginException {
        String source = pkg.readText(manifest.script());
        State state = new State(cancelled, timeoutMs, manifest.name());
        try {
            return FACTORY.call(cx -> {
                cx.putThreadLocal("state", state);
                ScriptableObject scope = cx.initSafeStandardObjects();
                installConsole(cx, scope, manifest.name());
                cx.evaluateString(scope, source, manifest.script(), 1, null);
                Object f = scope.get(function, scope);
                if (!(f instanceof Function fn)) {
                    throw new Failure(new PluginException("The script " + manifest.script() + " has no function named \"" + function + "\"."));
                }
                Object result = fn.call(cx, scope, scope, new Object[]{text, toJs(cx, scope, options), toJs(cx, scope, context)});
                try {
                    return asText(result);
                } catch (PluginException e) {
                    throw new Failure(e);
                }
            });
        } catch (Stop stop) {
            throw new PluginException(stop.reason);
        } catch (Failure f) {
            throw f.error;
        } catch (RhinoException e) {
            throw new PluginException(describe(e), e);
        } catch (StackOverflowError e) {
            throw new PluginException("The plugin used too much stack. Does a function call itself without end?");
        } catch (OutOfMemoryError e) {
            throw new PluginException("The plugin ran out of memory.");
        } catch (RuntimeException e) {
            throw new PluginException("The plugin failed: " + e, e);
        }
    }

    private static String asText(Object result) throws PluginException {
        if (result == null || Undefined.isUndefined(result)) return null;
        if (result instanceof CharSequence || (result instanceof Scriptable o && "String".equals(o.getClassName()))) {
            String s = Context.toString(result);
            if (s.length() > MAX_RESULT_CHARS) throw new PluginException("The plugin returned more text than OcelotEdit can hold.");
            return s;
        }
        throw new PluginException("The function must return text (or nothing), but it returned " + org.mozilla.javascript.ScriptRuntime.typeof(result) + ".");
    }

    private static String describe(RhinoException e) {
        StringBuilder sb = new StringBuilder(e.details());
        if (e.sourceName() != null && e.lineNumber() > 0) sb.append(" (").append(e.sourceName()).append(", line ").append(e.lineNumber()).append(')');
        return sb.toString();
    }

    /** Plain data (text, numbers, true and false, lists, and objects of those) as a script object. Nothing from Java is exposed. */
    private static Scriptable toJs(Context cx, Scriptable scope, Map<String, Object> values) {
        Scriptable o = cx.newObject(scope);
        for (Map.Entry<String, Object> e : values.entrySet()) ScriptableObject.putProperty(o, e.getKey(), value(cx, scope, e.getValue()));
        return o;
    }

    @SuppressWarnings("unchecked")
    private static Object value(Context cx, Scriptable scope, Object v) {
        if (v == null || v instanceof String || v instanceof Boolean || v instanceof Double) return v;
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof Map<?, ?> m) return toJs(cx, scope, (Map<String, Object>) m);
        if (v instanceof java.util.List<?> list) {
            Object[] items = new Object[list.size()];
            for (int i = 0; i < items.length; i++) items[i] = value(cx, scope, list.get(i));
            return cx.newArray(scope, items);
        }
        return String.valueOf(v);
    }

    /** console.log and friends, written to the standard error stream (visible when OcelotEdit is started from a terminal). */
    private static void installConsole(Context cx, Scriptable scope, String pluginName) {
        Scriptable console = cx.newObject(scope);
        for (String name : new String[]{"log", "info", "warn", "error"}) {
            ScriptableObject.putProperty(console, name, new BaseFunction() {
                @Override
                public Object call(Context c, Scriptable s, Scriptable thisObj, Object[] args) {
                    StringBuilder sb = new StringBuilder("[" + pluginName + "] ");
                    for (int i = 0; i < args.length; i++) {
                        if (i > 0) sb.append(' ');
                        sb.append(Context.toString(args[i]));
                    }
                    System.err.println(sb);
                    return Undefined.instance;
                }
            });
        }
        ScriptableObject.putProperty(scope, "console", console);
    }
}
