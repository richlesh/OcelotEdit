/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which part of the document a command is given, for every mode. */
public class PluginEditTest {

    private static final String DOC = "one\ntwo\nthree\n"; // one: 0-3, two: 4-7, three: 8-13

    private static PluginEdit plan(String mode, String full, int selectionStart, int selectionEnd, int caret) {
        return PluginEdit.plan(mode, full, selectionStart, selectionEnd, caret);
    }

    private static void assertPart(PluginEdit e, int from, int to, String input) {
        assertEquals("from", from, e.from());
        assertEquals("to", to, e.to());
        assertEquals("input", input, e.input());
    }

    @Test
    public void replaceTakesTheSelectionOrTheWholeDocument() {
        assertPart(plan("replace", DOC, 5, 5, 5), 0, 14, DOC);
        assertFalse(plan("replace", DOC, 5, 5, 5).selected());
        assertPart(plan("replace", DOC, 4, 7, 7), 4, 7, "two");
        assertTrue(plan("replace", DOC, 4, 7, 7).selected());
    }

    @Test
    public void insertTakesTheSelectionOrNothingAtTheCaret() {
        assertPart(plan("insert", DOC, 5, 5, 5), 5, 5, "");
        assertPart(plan("insert", DOC, 4, 7, 7), 4, 7, "two");
    }

    @Test
    public void linesTakesTheWholeLinesTheCaretOrSelectionTouches() {
        assertPart(plan("lines", DOC, 5, 5, 5), 4, 8, "two\n");
        assertEquals("the caret was one character into the line", 1, plan("lines", DOC, 5, 5, 5).caretColumn());
        assertPart(plan("lines", DOC, 0, 0, 0), 0, 4, "one\n");
        assertPart(plan("lines", DOC, 3, 3, 3), 0, 4, "one\n"); // the caret at the end of a line is still on that line
        assertPart(plan("lines", DOC, 5, 10, 10), 4, 14, "two\nthree\n"); // from the middle of one line to the middle of another
        assertPart(plan("lines", DOC, 1, 13, 13), 0, 14, DOC);
    }

    @Test
    public void aSelectionThatEndsAfterALineBreakDoesNotReachTheNextLine() {
        assertPart(plan("lines", DOC, 4, 8, 8), 4, 8, "two\n");
        assertPart(plan("lines", DOC, 0, 8, 8), 0, 8, "one\ntwo\n");
    }

    @Test
    public void theLastLineMayHaveNoLineBreak() {
        assertPart(plan("lines", "a\nb", 3, 3, 3), 2, 3, "b");
        assertPart(plan("lines", "a\nb", 2, 3, 3), 2, 3, "b");
        assertPart(plan("lines", "only", 2, 2, 2), 0, 4, "only");
    }

    @Test
    public void anEmptyLineAndTheEndOfTheDocumentAreHandled() {
        assertPart(plan("lines", "a\n\nb", 2, 2, 2), 2, 3, "\n");
        assertPart(plan("lines", "a\n", 2, 2, 2), 2, 2, ""); // the caret after the last line break: an empty last line
        assertPart(plan("lines", "", 0, 0, 0), 0, 0, "");
    }

    @Test
    public void selectionTakesTheSelectionOrTheCaretsLineWithoutItsBreak() {
        assertPart(plan("selection", DOC, 5, 7, 7), 5, 7, "wo");
        assertPart(plan("selection", DOC, 5, 5, 5), 4, 7, "two");
        assertPart(plan("selection", DOC, 3, 3, 3), 0, 3, "one");
        assertPart(plan("selection", "a\n\nb", 2, 2, 2), 2, 2, "");
        assertPart(plan("selection", "only", 4, 4, 4), 0, 4, "only");
    }

    @Test
    public void positionsOutsideTheDocumentAreHeldInside() {
        assertPart(plan("replace", "abc", -5, 99, 0), 0, 3, "abc");
        assertPart(plan("lines", "abc", 99, 99, 99), 0, 3, "abc");
        assertPart(plan("insert", "abc", 9, 2, 9), 3, 3, "");
    }

    @Test
    public void onlyASelectionThatIsNotAnInsertIsSelectedAfterwards() {
        assertTrue(plan("replace", DOC, 4, 7, 7).selectsResult());
        assertTrue(plan("lines", DOC, 4, 7, 7).selectsResult());
        assertTrue(plan("selection", DOC, 4, 7, 7).selectsResult());
        assertFalse(plan("insert", DOC, 4, 7, 7).selectsResult());
        assertFalse(plan("lines", DOC, 5, 5, 5).selectsResult());
    }

    @Test
    public void theCaretStaysInItsPlaceInTheLine() {
        PluginEdit e = plan("lines", DOC, 5, 5, 5); // "two\n", the caret after the t
        assertEquals("the line grew by 3 at the front", 4 + 1 + 3, e.caretAfter("// two\n"));
        assertEquals("the line shrank by 3, so the caret goes to the start of the line", 0, plan("lines", "// two\n", 3, 3, 3).caretAfter("two\n"));
        assertEquals("and keeps its place when the line is longer than the caret was in", 2, plan("lines", "// two\n", 5, 5, 5).caretAfter("two\n"));
        assertEquals("not past the end of the line", 4 + 3, plan("lines", DOC, 7, 7, 7).caretAfter("two\n")); // caret at the end stays at the end
        assertEquals("a result that is empty", 4, plan("selection", DOC, 5, 5, 5).caretAfter(""));
    }

    @Test
    public void afterAnInsertTheCaretIsPastWhatWasInserted() {
        assertEquals(5 + 4, plan("insert", DOC, 5, 5, 5).caretAfter("abcd"));
        assertEquals(4 + 1, plan("insert", DOC, 4, 7, 7).caretAfter("x"));
    }
}
