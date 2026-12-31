/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import java.util.HashMap;
import java.util.Map;

/** Which fold finder to use for a syntax style. */
public final class FoldFinders {

    private FoldFinders() {}

    private static final Map<String, FoldFinder> BY_STYLE = new HashMap<>();

    private static void use(FoldFinder finder, String... styles) {
        for (String s : styles) BY_STYLE.put(s, finder);
    }

    static {
        // slashSlash, slashStar, hash, backtick, tripleQuote
        use(new BraceFoldFinder(true, true, false, false, false),
                SyntaxConstants.SYNTAX_STYLE_C, SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, SyntaxConstants.SYNTAX_STYLE_CSHARP,
                SyntaxConstants.SYNTAX_STYLE_ACTIONSCRIPT, SyntaxConstants.SYNTAX_STYLE_D, SyntaxConstants.SYNTAX_STYLE_DART,
                SyntaxConstants.SYNTAX_STYLE_PROTO, SyntaxConstants.SYNTAX_STYLE_RUST, SyntaxConstants.SYNTAX_STYLE_LESS,
                SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS);
        use(new BraceFoldFinder(true, true, false, false, true),
                SyntaxConstants.SYNTAX_STYLE_JAVA, SyntaxConstants.SYNTAX_STYLE_KOTLIN, SyntaxConstants.SYNTAX_STYLE_SCALA,
                SyntaxConstants.SYNTAX_STYLE_GROOVY);
        use(new BraceFoldFinder(true, true, false, true, false),
                SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT, SyntaxConstants.SYNTAX_STYLE_GO);
        use(new BraceFoldFinder(true, true, true, false, false), SyntaxConstants.SYNTAX_STYLE_PHP);
        use(new BraceFoldFinder(false, true, false, false, false), SyntaxConstants.SYNTAX_STYLE_CSS);
        use(new BraceFoldFinder(false, false, true, false, false), SyntaxConstants.SYNTAX_STYLE_PERL);
        use(new BraceFoldFinder(false, false, false, false, false), SyntaxConstants.SYNTAX_STYLE_JSON);
        use(new TagFoldFinder(true), SyntaxConstants.SYNTAX_STYLE_HTML);
        use(new TagFoldFinder(false), SyntaxConstants.SYNTAX_STYLE_XML, SyntaxConstants.SYNTAX_STYLE_MXML);
        use(new IndentFoldFinder(4), SyntaxConstants.SYNTAX_STYLE_PYTHON, SyntaxConstants.SYNTAX_STYLE_YAML);
        use(new MarkdownFoldFinder(), SyntaxConstants.SYNTAX_STYLE_MARKDOWN);
    }

    /** The finder for an RSyntaxTextArea style constant, or null if this package does not fold it. */
    public static FoldFinder forStyle(String style) {
        return BY_STYLE.get(style);
    }

    /** The styles this package folds. */
    public static java.util.Set<String> styles() {
        return java.util.Collections.unmodifiableSet(BY_STYLE.keySet());
    }
}
