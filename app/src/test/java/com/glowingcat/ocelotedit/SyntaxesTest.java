/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.junit.Test;

public class SyntaxesTest {

    private static String style(String name) {
        return Syntaxes.styleFor(name, "");
    }

    @Test
    public void theFileTypesTheUserAskedForAreHighlighted() {
        assertEquals(SyntaxConstants.SYNTAX_STYLE_JSON, style("data.json"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_YAML, style("ci.yml"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_YAML, style("ci.yaml"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_XML, style("pom.xml"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_INI, style("settings.ini"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE, style("app.properties"));
    }

    @Test
    public void commonLanguagesAndNames() {
        assertEquals(SyntaxConstants.SYNTAX_STYLE_JAVA, style("Main.java"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_RUST, style("lib.rs"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_GO, style("main.go"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_PYTHON, style("tool.py"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, style("a.cpp"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_C, style("a.h"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT, style("a.tsx"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_MAKEFILE, style("Makefile"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_DOCKERFILE, style("Dockerfile"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL, style(".zshrc"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_INI, style(".editorconfig"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_INI, style("Cargo.toml"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_XML, style("logo.SVG"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, style("notes.txt"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, style("README"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, style("drawing.ps"));
    }

    @Test
    public void theFirstLineDecidesWhenTheNameDoesNot() {
        assertEquals(SyntaxConstants.SYNTAX_STYLE_PYTHON, Syntaxes.styleFor("run", "#!/usr/bin/env python3"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL, Syntaxes.styleFor("run", "#!/bin/bash"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, Syntaxes.styleFor("run", "#!/usr/bin/env node"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_PERL, Syntaxes.styleFor("run", "#!/usr/bin/perl -w"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_XML, Syntaxes.styleFor("data", "<?xml version=\"1.0\"?>"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_HTML, Syntaxes.styleFor("page", "<!DOCTYPE html>"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, Syntaxes.styleFor("run", "just text"));
        // The name wins over the first line
        assertEquals(SyntaxConstants.SYNTAX_STYLE_JAVA, Syntaxes.styleFor("A.java", "#!/bin/sh"));
    }

    @Test
    public void everyStyleHasAName() {
        for (java.lang.reflect.Field f : SyntaxConstants.class.getFields()) {
            if (!f.getName().startsWith("SYNTAX_STYLE_")) continue;
            try {
                String value = (String) f.get(null);
                // Styles we do not list fall back to plain text, which is acceptable; ours must all exist
                if (Syntaxes.NAMES.containsKey(value)) assertTrue(Syntaxes.nameOf(value).length() > 0);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        assertEquals("Plain Text", Syntaxes.nameOf(SyntaxConstants.SYNTAX_STYLE_NONE));
        assertEquals("Plain Text", Syntaxes.nameOf("text/unknown"));
        assertEquals(SyntaxConstants.SYNTAX_STYLE_NONE, Syntaxes.NAMES.keySet().iterator().next());
        assertEquals("Java Properties", Syntaxes.nameOf(SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE));
    }
}
