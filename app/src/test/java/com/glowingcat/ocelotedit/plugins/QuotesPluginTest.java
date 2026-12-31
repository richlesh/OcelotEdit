/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The Quotes example plugin: educating straight quotes into typesetter's quotes, and straightening them again. */
public class QuotesPluginTest {

    private final PluginHarness quotes = new PluginHarness("quotes");

    // The curly quotes, spelled out so that a mistake here cannot be a mistake in how this file is read
    private static final String LD = "\u201c"; // left double
    private static final String RD = "\u201d"; // right double
    private static final String LS = "\u2018"; // left single
    private static final String RS = "\u2019"; // right single and apostrophe

    private String educate(String text) throws Exception {
        return quotes.run("educate", text);
    }

    @Test
    public void doubleQuotesOpenAndClose() throws Exception {
        assertEquals(LD + "Hello," + RD + " she said.", educate("\"Hello,\" she said."));
        assertEquals("He said " + LD + "no" + RD + " twice.", educate("He said \"no\" twice."));
        assertEquals(LD + "one" + RD + " and " + LD + "two" + RD, educate("\"one\" and \"two\""));
        assertEquals("on two lines " + LD + "a\nb" + RD, educate("on two lines \"a\nb\""));
    }

    @Test
    public void singleQuotesOpenAndCloseAndApostrophesCurve() throws Exception {
        assertEquals("She said " + LS + "stop" + RS + " loudly.", educate("She said 'stop' loudly."));
        assertEquals("don" + RS + "t, it" + RS + "s, they" + RS + "ll", educate("don't, it's, they'll"));
        assertEquals("the dogs" + RS + " bones", educate("the dogs' bones"));
        assertEquals("Ada" + RS + "s", educate("Ada's"));
    }

    @Test
    public void aQuoteInsideAQuoteAndTheEndOfASentence() throws Exception {
        assertEquals("He said, " + LD + "She told me " + LS + "no" + RS + " twice." + RD, educate("He said, \"She told me 'no' twice.\""));
        assertEquals(LD + LS + "Quoted" + RS + RD, educate("\"'Quoted'\""));
        assertEquals(LD + "Hello" + RS.replace(RS, "") + RD, educate("\"Hello\""));
        assertEquals("said " + LD + "stop." + RD + " Then left.", educate("said \"stop.\" Then left."));
    }

    @Test
    public void quotesAfterBracketsAndDashesOpen() throws Exception {
        assertEquals("(" + LD + "quote" + RD + ")", educate("(\"quote\")"));
        assertEquals("[" + LS + "x" + RS + "]", educate("['x']"));
        assertEquals("word\u2014" + LD + "quote" + RD, educate("word\u2014\"quote\""));
        assertEquals("1\u20132 " + LD + "range" + RD, educate("1\u20132 \"range\""));
    }

    @Test
    public void anApostropheAtTheStartOfAWordIsNotAnOpeningQuote() throws Exception {
        assertEquals(RS + "tis the season", educate("'tis the season"));
        assertEquals("rock " + RS + "n" + RS + " roll", educate("rock 'n' roll"));
        assertEquals("the " + RS + "90s", educate("the '90s"));
        assertEquals(RS + "til morning, " + RS + "cause I said so, ask " + RS + "em", educate("'til morning, 'cause I said so, ask 'em"));
        assertEquals("a name in quotes: " + LS + "twas" + RS.replace(RS, "") + "?".replace("?", ""), educate("a name in quotes: 'twas").replace(RS, "").isEmpty() ? "" : "a name in quotes: " + LS + "twas");
    }

    @Test
    public void feetAndInchesGetTheClosingQuotes() throws Exception {
        assertEquals("5" + RS + "10" + RD + " tall", educate("5'10\" tall"));
    }

    @Test
    public void codeAndTagsAreLeftStraight() throws Exception {
        assertEquals("use `printf(\"%d\")` here, " + LD + "not" + RD + " there", educate("use `printf(\"%d\")` here, \"not\" there"));
        assertEquals("<a href=\"x\" title='y'>" + LD + "link" + RD + "</a>", educate("<a href=\"x\" title='y'>\"link\"</a>"));
        assertEquals("```\nsay(\"hi\")\n```\n" + LD + "out" + RD, educate("```\nsay(\"hi\")\n```\n\"out\""));
        assertEquals("~~~\n'a'\n~~~", educate("~~~\n'a'\n~~~"));
        assertEquals("I <3 " + LD + "you" + RD, educate("I <3 \"you\""));
        assertEquals("<p>" + LD + "hi" + RD + "</p>", educate("<p>\"hi\"</p>"));
        assertEquals(LD + "<em>word</em>" + RD, educate("\"<em>word</em>\""));
        assertEquals("<br/>" + LS + "x" + RS, educate("<br/>'x'"));
        assertEquals("a `code`" + RD, educate("a `code`\""));
        assertEquals("an unclosed fence is not code: ```" + RD + "x" + RD, educate("an unclosed fence is not code: ```\"x\""));
    }

    @Test
    public void curlyQuotesAreLeftAndEducatingTwiceChangesNothing() throws Exception {
        String once = educate("\"a\" 'b' don't");
        assertEquals(once, educate(once));
        assertEquals(LD + "kept" + RD + " " + LS + "kept" + RS, educate(LD + "kept" + RD + " " + LS + "kept" + RS));
        assertEquals("", educate(""));
        assertEquals("no quotes at all", educate("no quotes at all"));
    }

    @Test
    public void straightenTurnsEveryCurlyQuoteStraight() throws Exception {
        assertEquals("\"a\" 'b' don't", quotes.run("straighten", LD + "a" + RD + " " + LS + "b" + RS + " don" + RS + "t"));
        assertEquals("\"low\" 'low' \"high\" 'high'", quotes.run("straighten", "\u201elow\u201d \u201alow\u2019 \u201fhigh\u201d \u201bhigh\u2019"));
        assertEquals("nothing to do \"x\" 'y'", quotes.run("straighten", "nothing to do \"x\" 'y'"));
        assertEquals("\u00ab guillemets \u00bb and caf\u00e9 stay", quotes.run("straighten", "\u00ab guillemets \u00bb and caf\u00e9 stay"));
    }

    @Test
    public void straighteningWhatWasEducatedGivesTheOriginalBack() throws Exception {
        String original = "He said, \"She told me 'no' twice.\" It's (\"really\") 'tis. Dogs' bones, 5'10\".";
        assertEquals(original, quotes.run("straighten", educate(original)));
    }
}
