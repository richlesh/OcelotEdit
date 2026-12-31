/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

public class ScriptRunnerTest {

    private static final Map<String, Object> NONE = Map.of();

    private static String run(String script, String function, String text, Map<String, Object> options) throws Exception {
        File dir = PluginFiles.folder(PluginFiles.tempDir(), "p", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("t", "Test", "{\"label\":\"T\",\"function\":\"f\"}"),
                "main.js", script));
        PluginPackage pkg = PluginPackage.open(dir);
        PluginManifest m = PluginManifest.parse(pkg.readText("plugin.json"));
        return ScriptRunner.run(pkg, m, function, text, options, Map.of("selection", true, "fileName", "a.txt"), () -> false);
    }

    private static String failure(String script, String function) throws Exception {
        try {
            run(script, function, "x", NONE);
        } catch (PluginException e) {
            return e.getMessage();
        }
        fail("expected a failure");
        return null;
    }

    @Test
    public void theFunctionGetsTheTextTheOptionsAndTheContext() throws Exception {
        String script = "function f(text, options, context) { return text + '|' + options.width + '|' + options.name + '|' + options.on + '|' + context.fileName + '|' + context.selection; }";
        assertEquals("abc|80|Zed|true|a.txt|true", run(script, "f", "abc", Map.of("width", 80.0, "name", "Zed", "on", true)));
    }

    @Test
    public void objectsAndListsInTheOptionsReachTheScript() throws Exception {
        Map<String, Object> entry1 = new java.util.LinkedHashMap<>(Map.of("name", "a.txt", "size", 12.0, "directory", false));
        Map<String, Object> entry2 = new java.util.LinkedHashMap<>(Map.of("name", "sub", "size", 0, "directory", true));
        Map<String, Object> folder = new java.util.LinkedHashMap<>();
        folder.put("path", "/tmp/x");
        folder.put("entries", java.util.List.of(entry1, entry2));
        folder.put("error", null);
        String script = "function f(text, options) { var e = options.folder.entries; "
                + "return [options.folder.path, e.length, e[0].name, e[0].size + 1, e[1].directory, options.folder.error, Array.isArray(e), typeof e[1].size].join('|'); }";
        assertEquals("/tmp/x|2|a.txt|13|true||true|number", run(script, "f", "x", Map.of("folder", folder)));
    }

    @Test
    public void returningNothingMeansNoChange() throws Exception {
        assertNull(run("function f(t) { }", "f", "x", NONE));
        assertNull(run("function f(t) { return null; }", "f", "x", NONE));
        assertNull(run("function f(t) { return undefined; }", "f", "x", NONE));
    }

    @Test
    public void anEmptyStringIsAResultAndATextObjectToo() throws Exception {
        assertEquals("", run("function f(t) { return ''; }", "f", "x", NONE));
        assertEquals("s", run("function f(t) { return new String('s'); }", "f", "x", NONE));
        assertEquals("ab", run("function f(t) { var a = 'a'; for (var i = 0; i < 1; i++) a += 'b'; return a; }", "f", "x", NONE));
    }

    @Test
    public void somethingThatIsNotTextIsReportedWithItsType() throws Exception {
        assertTrue(failure("function f(t) { return 42; }", "f").contains("number"));
        assertTrue(failure("function f(t) { return {a: 1}; }", "f").contains("object"));
    }

    @Test
    public void aMissingFunctionAndAScriptErrorSayWhatAndWhere() throws Exception {
        assertTrue(failure("function g() {}", "f").contains("no function named \"f\""));
        String m = failure("function f(t) {\n  return nope.x;\n}", "f");
        assertTrue(m, m.contains("nope") && m.contains("main.js") && m.contains("line 2"));
        String thrown = failure("function f(t) { throw new Error('bad input'); }", "f");
        assertTrue(thrown, thrown.contains("bad input"));
        assertTrue(failure("function f( {", "f").length() > 0);
    }

    @Test
    public void modernSyntaxWorks() throws Exception {
        String script = "const up = (s) => s.toUpperCase();\n"
                + "function f(t, {n = 1} = {}) { let r = [...t].map(c => up(c)); let out = ''; for (let c of r) out += c; return `${out}${'!'.repeat(n)}`; }";
        assertEquals("ABC!", run(script, "f", "abc", NONE));
    }

    @Test
    public void whatTheEngineDoesNotUnderstandIsReportedAsASyntaxError() throws Exception {
        // These are not supported by the JavaScript engine; the Developer Guide lists them
        for (String unsupported : new String[]{"class A {}", "async function g() {}", "for (const c of 'ab') {}"}) {
            String m = failure(unsupported + "\nfunction f(t) { return t; }", "f");
            assertTrue(unsupported + " -> " + m, m.contains("main.js"));
        }
    }

    @Test
    public void textWithAccentsAndEmojiSurvives() throws Exception {
        String s = "caf\u00e9 \uD83D\uDE00 \u00fcber";
        assertEquals(s.toUpperCase(), run("function f(t) { return t.toUpperCase(); }", "f", s, NONE));
    }

    @Test
    public void scriptsCannotReachJavaOrTheSystem() throws Exception {
        assertEquals("undefined|undefined|undefined", run("function f(t) { return typeof Packages + '|' + typeof java + '|' + typeof importPackage; }", "f", "x", NONE));
        assertEquals("undefined", run("function f(t) { return typeof require; }", "f", "x", NONE));
        // Getting at the Function constructor to build a new scope still finds no Java
        assertEquals("undefined", run("function f(t) { return (function(){}).constructor('return typeof Packages')(); }", "f", "x", NONE));
        // A Java class cannot be had through a string value either
        String m = failure("function f(t) { return 'x'.getClass().forName('java.io.File').getName(); }", "f");
        assertTrue(m, m.length() > 0);
        // And a script cannot see the hosting objects through its own scope
        assertEquals("false", run("function f(t) { return String(typeof this.Context === 'object'); }", "f", "x", NONE));
    }

    @Test
    public void aRunawayLoopIsStopped() throws Exception {
        long start = System.currentTimeMillis();
        File dir = PluginFiles.folder(PluginFiles.tempDir(), "p", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("t", "Test", "{\"label\":\"T\",\"function\":\"f\"}"),
                "main.js", "function f(t) { while (true) {} }"));
        PluginPackage pkg = PluginPackage.open(dir);
        try {
            ScriptRunner.run(pkg, PluginManifest.parse(pkg.readText("plugin.json")), "f", "x", NONE, NONE, () -> false, 700);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("was stopped"));
        }
        assertTrue("stopped soon after the limit", System.currentTimeMillis() - start < 5000);
    }

    @Test
    public void theStopMessageNamesTheLimitThatWasUsed() throws Exception {
        File dir = PluginFiles.folder(PluginFiles.tempDir(), "p", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("t", "Test", "{\"label\":\"T\",\"function\":\"f\"}"),
                "main.js", "function f(t) { while (true) {} }"));
        PluginPackage pkg = PluginPackage.open(dir);
        try {
            ScriptRunner.run(pkg, PluginManifest.parse(pkg.readText("plugin.json")), "f", "x", NONE, NONE, () -> false, 1000);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("more than 1 second ") && e.getMessage().contains("Settings"));
        }
        assertEquals("2 seconds", ScriptRunner.describeTime(2000));
        assertEquals("700 ms", ScriptRunner.describeTime(700));
    }

    @Test
    public void theResultLimitIs64MOrFourTimesTheInput() {
        assertEquals(64 * 1024 * 1024, ScriptRunner.maxResultChars(0));
        assertEquals(64 * 1024 * 1024, ScriptRunner.maxResultChars(16 * 1024 * 1024));
        assertEquals(360_000_000, ScriptRunner.maxResultChars(90_000_000));
        assertEquals("never more than a Java string can hold", Integer.MAX_VALUE - 8, ScriptRunner.maxResultChars(1_000_000_000));
    }

    @Test
    public void aResultOverTheLimitIsRefusedWithTheNumbers() throws Exception {
        // 64M + 1 characters from a 1-character input
        String msg;
        try {
            run("function f(t) { return 'x'.repeat(64 * 1024 * 1024 + 1); }", "f", "x", NONE);
            fail();
            return;
        } catch (PluginException e) {
            msg = e.getMessage();
        }
        assertTrue(msg, msg.contains("67,108,865") && msg.contains("67,108,864") && msg.contains("not changed"));
    }

    @Test
    public void aBigInputMayGrowPast64M() throws Exception {
        // 20M characters in, 80M out: over 64M, but within 4 times the input
        String in = "a".repeat(20 * 1024 * 1024);
        String out = run("function f(t) { return t + t + t + t; }", "f", in, NONE);
        assertEquals(80 * 1024 * 1024, out.length());
    }

    @Test
    public void aScriptCannotCatchTheStop() throws Exception {
        File dir = PluginFiles.folder(PluginFiles.tempDir(), "p", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("t", "Test", "{\"label\":\"T\",\"function\":\"f\"}"),
                "main.js", "function f(t) { for (;;) { try { while (true) {} } catch (e) { } finally { } } }"));
        PluginPackage pkg = PluginPackage.open(dir);
        try {
            ScriptRunner.run(pkg, PluginManifest.parse(pkg.readText("plugin.json")), "f", "x", NONE, NONE, () -> false, 700);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("was stopped"));
        }
    }

    @Test
    public void cancellingStopsTheScript() throws Exception {
        File dir = PluginFiles.folder(PluginFiles.tempDir(), "p", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("t", "Test", "{\"label\":\"T\",\"function\":\"f\"}"),
                "main.js", "function f(t) { while (true) {} }"));
        PluginPackage pkg = PluginPackage.open(dir);
        AtomicBoolean cancel = new AtomicBoolean();
        new Thread(() -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            cancel.set(true);
        }).start();
        try {
            ScriptRunner.run(pkg, PluginManifest.parse(pkg.readText("plugin.json")), "f", "x", NONE, NONE, cancel::get);
            fail();
        } catch (PluginException e) {
            assertEquals("Cancelled", e.getMessage());
        }
    }

    @Test
    public void endlessRecursionIsReportedNotACrash() throws Exception {
        String m = failure("function f(t) { return f(t); }", "f");
        assertTrue(m, m.length() > 0);
    }

    @Test
    public void eachRunStartsFromScratch() throws Exception {
        String script = "var count = (typeof count === 'undefined' ? 0 : count) + 1; function f(t) { return String(count); }";
        assertEquals("1", run(script, "f", "x", NONE));
        assertEquals("1", run(script, "f", "x", NONE));
    }

    @Test
    public void consoleLogDoesNotFail() throws Exception {
        assertEquals("ok", run("function f(t) { console.log('hello', 1); console.warn('w'); return 'ok'; }", "f", "x", NONE));
    }
}
