/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Chooses a syntax highlighting mode from a file's name and first line. */
final class Syntaxes {

    private Syntaxes() {}

    /** Every mode offered in the status bar, as style constant to display name. Plain text first. */
    static final Map<String, String> NAMES = new LinkedHashMap<>();
    private static final Map<String, String> BY_EXTENSION = new HashMap<>();
    private static final Map<String, String> BY_FILE_NAME = new HashMap<>();

    private static void names(String... pairs) {
        for (int i = 0; i < pairs.length; i += 2) NAMES.put(pairs[i], pairs[i + 1]);
    }

    private static void ext(String style, String... extensions) {
        for (String e : extensions) BY_EXTENSION.put(e, style);
    }

    static {
        names(SyntaxConstants.SYNTAX_STYLE_NONE, "Plain Text",
                SyntaxConstants.SYNTAX_STYLE_ACTIONSCRIPT, "ActionScript",
                SyntaxConstants.SYNTAX_STYLE_ASSEMBLER_X86, "Assembly (x86)",
                SyntaxConstants.SYNTAX_STYLE_ASSEMBLER_6502, "Assembly (6502)",
                SyntaxConstants.SYNTAX_STYLE_BBCODE, "BBCode",
                SyntaxConstants.SYNTAX_STYLE_C, "C",
                SyntaxConstants.SYNTAX_STYLE_CLOJURE, "Clojure",
                SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, "C++",
                SyntaxConstants.SYNTAX_STYLE_CSHARP, "C#",
                SyntaxConstants.SYNTAX_STYLE_CSS, "CSS",
                SyntaxConstants.SYNTAX_STYLE_CSV, "CSV",
                SyntaxConstants.SYNTAX_STYLE_D, "D",
                SyntaxConstants.SYNTAX_STYLE_DART, "Dart",
                SyntaxConstants.SYNTAX_STYLE_DELPHI, "Delphi",
                SyntaxConstants.SYNTAX_STYLE_DOCKERFILE, "Dockerfile",
                SyntaxConstants.SYNTAX_STYLE_DTD, "DTD",
                SyntaxConstants.SYNTAX_STYLE_FORTRAN, "Fortran",
                SyntaxConstants.SYNTAX_STYLE_GO, "Go",
                SyntaxConstants.SYNTAX_STYLE_GROOVY, "Groovy",
                SyntaxConstants.SYNTAX_STYLE_HANDLEBARS, "Handlebars",
                SyntaxConstants.SYNTAX_STYLE_HOSTS, "Hosts",
                SyntaxConstants.SYNTAX_STYLE_HTACCESS, ".htaccess",
                SyntaxConstants.SYNTAX_STYLE_HTML, "HTML",
                SyntaxConstants.SYNTAX_STYLE_INI, "INI",
                SyntaxConstants.SYNTAX_STYLE_JAVA, "Java",
                SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, "JavaScript",
                SyntaxConstants.SYNTAX_STYLE_JSON, "JSON",
                SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS, "JSON with Comments",
                SyntaxConstants.SYNTAX_STYLE_JSP, "JSP",
                SyntaxConstants.SYNTAX_STYLE_KOTLIN, "Kotlin",
                SyntaxConstants.SYNTAX_STYLE_LATEX, "LaTeX",
                SyntaxConstants.SYNTAX_STYLE_LESS, "Less",
                SyntaxConstants.SYNTAX_STYLE_LISP, "Lisp",
                SyntaxConstants.SYNTAX_STYLE_LUA, "Lua",
                SyntaxConstants.SYNTAX_STYLE_MAKEFILE, "Makefile",
                SyntaxConstants.SYNTAX_STYLE_MARKDOWN, "Markdown",
                SyntaxConstants.SYNTAX_STYLE_MXML, "MXML",
                SyntaxConstants.SYNTAX_STYLE_NSIS, "NSIS",
                SyntaxConstants.SYNTAX_STYLE_PERL, "Perl",
                SyntaxConstants.SYNTAX_STYLE_PHP, "PHP",
                SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE, "Java Properties",
                SyntaxConstants.SYNTAX_STYLE_PROTO, "Protocol Buffers",
                SyntaxConstants.SYNTAX_STYLE_PYTHON, "Python",
                SyntaxConstants.SYNTAX_STYLE_RUBY, "Ruby",
                SyntaxConstants.SYNTAX_STYLE_RUST, "Rust",
                SyntaxConstants.SYNTAX_STYLE_SAS, "SAS",
                SyntaxConstants.SYNTAX_STYLE_SCALA, "Scala",
                SyntaxConstants.SYNTAX_STYLE_SQL, "SQL",
                SyntaxConstants.SYNTAX_STYLE_TCL, "Tcl",
                SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT, "TypeScript",
                SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL, "Shell Script",
                SyntaxConstants.SYNTAX_STYLE_VISUAL_BASIC, "Visual Basic",
                SyntaxConstants.SYNTAX_STYLE_WINDOWS_BATCH, "Windows Batch",
                SyntaxConstants.SYNTAX_STYLE_XML, "XML",
                SyntaxConstants.SYNTAX_STYLE_YAML, "YAML");

        ext(SyntaxConstants.SYNTAX_STYLE_JAVA, "java");
        ext(SyntaxConstants.SYNTAX_STYLE_KOTLIN, "kt", "kts");
        ext(SyntaxConstants.SYNTAX_STYLE_SCALA, "scala", "sc");
        ext(SyntaxConstants.SYNTAX_STYLE_GROOVY, "groovy", "gradle", "gvy");
        ext(SyntaxConstants.SYNTAX_STYLE_C, "c", "h");
        ext(SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, "cc", "cpp", "cxx", "c++", "hpp", "hh", "hxx", "h++", "ino");
        ext(SyntaxConstants.SYNTAX_STYLE_CSHARP, "cs", "csx");
        ext(SyntaxConstants.SYNTAX_STYLE_D, "d");
        ext(SyntaxConstants.SYNTAX_STYLE_DART, "dart");
        ext(SyntaxConstants.SYNTAX_STYLE_GO, "go");
        ext(SyntaxConstants.SYNTAX_STYLE_RUST, "rs");
        ext(SyntaxConstants.SYNTAX_STYLE_PYTHON, "py", "pyw", "pyi");
        ext(SyntaxConstants.SYNTAX_STYLE_RUBY, "rb", "rake", "gemspec", "ru");
        ext(SyntaxConstants.SYNTAX_STYLE_PERL, "pl", "pm", "t");
        ext(SyntaxConstants.SYNTAX_STYLE_PHP, "php", "phtml");
        ext(SyntaxConstants.SYNTAX_STYLE_LUA, "lua");
        ext(SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, "js", "mjs", "cjs", "jsx");
        ext(SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT, "ts", "tsx", "mts", "cts");
        ext(SyntaxConstants.SYNTAX_STYLE_JSON, "json", "geojson", "webmanifest", "har");
        ext(SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS, "jsonc", "jshintrc", "json5");
        ext(SyntaxConstants.SYNTAX_STYLE_YAML, "yaml", "yml");
        ext(SyntaxConstants.SYNTAX_STYLE_XML, "xml", "xsd", "xsl", "xslt", "plist", "svg", "xhtml", "rss", "atom",
                "wsdl", "xaml", "csproj", "vcxproj", "fxml", "storyboard", "resx", "kml", "gpx", "iml", "ant");
        ext(SyntaxConstants.SYNTAX_STYLE_HTML, "html", "htm", "shtml");
        ext(SyntaxConstants.SYNTAX_STYLE_JSP, "jsp", "jspf");
        ext(SyntaxConstants.SYNTAX_STYLE_CSS, "css");
        ext(SyntaxConstants.SYNTAX_STYLE_LESS, "less");
        // TOML has no mode of its own; its tables and key = value lines read well as INI
        ext(SyntaxConstants.SYNTAX_STYLE_INI, "ini", "cfg", "conf", "toml", "desktop", "editorconfig", "gitconfig", "inf", "reg");
        ext(SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE, "properties");
        ext(SyntaxConstants.SYNTAX_STYLE_SQL, "sql", "ddl");
        ext(SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL, "sh", "bash", "zsh", "ksh", "command");
        ext(SyntaxConstants.SYNTAX_STYLE_WINDOWS_BATCH, "bat", "cmd");
        ext(SyntaxConstants.SYNTAX_STYLE_MARKDOWN, "md", "markdown", "mdown");
        ext(SyntaxConstants.SYNTAX_STYLE_LATEX, "tex", "sty", "cls");
        ext(SyntaxConstants.SYNTAX_STYLE_CSV, "csv", "tsv");
        ext(SyntaxConstants.SYNTAX_STYLE_TCL, "tcl", "tk");
        ext(SyntaxConstants.SYNTAX_STYLE_VISUAL_BASIC, "vb", "vbs", "bas");
        ext(SyntaxConstants.SYNTAX_STYLE_FORTRAN, "f", "for", "f77", "f90", "f95");
        ext(SyntaxConstants.SYNTAX_STYLE_ASSEMBLER_X86, "asm", "nasm", "inc");
        ext(SyntaxConstants.SYNTAX_STYLE_LISP, "lisp", "lsp", "el", "cl", "scm");
        ext(SyntaxConstants.SYNTAX_STYLE_CLOJURE, "clj", "cljs", "cljc", "edn");
        ext(SyntaxConstants.SYNTAX_STYLE_PROTO, "proto");
        ext(SyntaxConstants.SYNTAX_STYLE_DTD, "dtd");
        ext(SyntaxConstants.SYNTAX_STYLE_SAS, "sas");
        ext(SyntaxConstants.SYNTAX_STYLE_HANDLEBARS, "hbs", "handlebars", "mustache");
        ext(SyntaxConstants.SYNTAX_STYLE_MXML, "mxml");
        ext(SyntaxConstants.SYNTAX_STYLE_NSIS, "nsi", "nsh");
        ext(SyntaxConstants.SYNTAX_STYLE_ACTIONSCRIPT, "as");
        ext(SyntaxConstants.SYNTAX_STYLE_BBCODE, "bbcode");
        ext(SyntaxConstants.SYNTAX_STYLE_MAKEFILE, "mk", "mak");
        ext(SyntaxConstants.SYNTAX_STYLE_DOCKERFILE, "dockerfile");

        for (String n : List.of("makefile", "gnumakefile")) BY_FILE_NAME.put(n, SyntaxConstants.SYNTAX_STYLE_MAKEFILE);
        BY_FILE_NAME.put("dockerfile", SyntaxConstants.SYNTAX_STYLE_DOCKERFILE);
        BY_FILE_NAME.put(".htaccess", SyntaxConstants.SYNTAX_STYLE_HTACCESS);
        BY_FILE_NAME.put("hosts", SyntaxConstants.SYNTAX_STYLE_HOSTS);
        BY_FILE_NAME.put(".editorconfig", SyntaxConstants.SYNTAX_STYLE_INI);
        BY_FILE_NAME.put(".gitconfig", SyntaxConstants.SYNTAX_STYLE_INI);
        BY_FILE_NAME.put(".jshintrc", SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS);
        for (String n : List.of(".bashrc", ".bash_profile", ".bash_aliases", ".zshrc", ".zprofile", ".zshenv", ".profile", ".kshrc")) {
            BY_FILE_NAME.put(n, SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL);
        }
        BY_FILE_NAME.put("gemfile", SyntaxConstants.SYNTAX_STYLE_RUBY);
        BY_FILE_NAME.put("rakefile", SyntaxConstants.SYNTAX_STYLE_RUBY);
        BY_FILE_NAME.put("vagrantfile", SyntaxConstants.SYNTAX_STYLE_RUBY);
    }

    /** The mode for a file, from its name first and then from its first line. Plain text if nothing matches. */
    static String styleFor(String fileName, String firstLine) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        String byName = BY_FILE_NAME.get(lower);
        if (byName != null) return byName;
        String byExtension = BY_EXTENSION.get(FileKind.extension(lower));
        if (byExtension != null) return byExtension;
        return fromFirstLine(firstLine == null ? "" : firstLine);
    }

    private static String fromFirstLine(String line) {
        String l = line.strip();
        if (l.startsWith("#!")) {
            String interpreter = l.toLowerCase(Locale.ROOT);
            if (interpreter.contains("python")) return SyntaxConstants.SYNTAX_STYLE_PYTHON;
            if (interpreter.contains("perl")) return SyntaxConstants.SYNTAX_STYLE_PERL;
            if (interpreter.contains("ruby")) return SyntaxConstants.SYNTAX_STYLE_RUBY;
            if (interpreter.contains("node") || interpreter.contains("deno") || interpreter.contains("bun")) {
                return SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT;
            }
            if (interpreter.contains("php")) return SyntaxConstants.SYNTAX_STYLE_PHP;
            if (interpreter.contains("lua")) return SyntaxConstants.SYNTAX_STYLE_LUA;
            if (interpreter.contains("tclsh") || interpreter.contains("wish")) return SyntaxConstants.SYNTAX_STYLE_TCL;
            if (interpreter.contains("sh")) return SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL;
        }
        String lower = l.toLowerCase(Locale.ROOT);
        if (lower.startsWith("<?xml")) return SyntaxConstants.SYNTAX_STYLE_XML;
        if (lower.startsWith("<!doctype html") || lower.startsWith("<html")) return SyntaxConstants.SYNTAX_STYLE_HTML;
        return SyntaxConstants.SYNTAX_STYLE_NONE;
    }

    /** The display name for a style, "Plain Text" for one we do not list. */
    static String nameOf(String style) {
        return NAMES.getOrDefault(style, "Plain Text");
    }
}
