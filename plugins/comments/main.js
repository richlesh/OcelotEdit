// Comments
//
// toggleLines  (mode "lines")      the whole lines the selection touches, or the caret's line
// toggleBlock  (mode "selection")  the selection exactly, or the caret's line if nothing is selected
//
// Both turn comments on when the text is not commented and off when it is. How a comment is written comes from
// context.syntax, the language shown in the status bar (and, for a file of plain text, from its extension).

function C(name) {
  return { name: name, line: "//", block: ["/*", "*/"] };
}

function Hash(name) {
  return { name: name, line: "#" };
}

var STYLES = {
  "text/actionscript": C("ActionScript"),
  "text/c": C("C"),
  "text/cpp": C("C++"),
  "text/cs": C("C#"),
  "text/d": C("D"),
  "text/dart": C("Dart"),
  "text/golang": C("Go"),
  "text/groovy": C("Groovy"),
  "text/java": C("Java"),
  "text/javascript": C("JavaScript"),
  "text/jshintrc": C("JSON with Comments"),
  "text/kotlin": C("Kotlin"),
  "text/less": C("Less"),
  "text/php": C("PHP"),
  "text/proto": C("Protocol Buffers"),
  "text/rust": C("Rust"),
  "text/scala": C("Scala"),
  "text/typescript": C("TypeScript"),
  "text/delphi": { name: "Delphi", line: "//", block: ["{", "}"] },
  "text/css": { name: "CSS", block: ["/*", "*/"] },
  "text/html": { name: "HTML", block: ["<!--", "-->"] },
  "text/xml": { name: "XML", block: ["<!--", "-->"] },
  "text/dtd": { name: "DTD", block: ["<!--", "-->"] },
  "text/mxml": { name: "MXML", block: ["<!--", "-->"] },
  "text/markdown": { name: "Markdown", block: ["<!--", "-->"] },
  "text/handlebars": { name: "Handlebars", block: ["{{!--", "--}}"] },
  "text/jsp": { name: "JSP", block: ["<%--", "--%>"] },
  "text/unix": Hash("Shell Script"),
  "text/python": Hash("Python"),
  "text/ruby": Hash("Ruby"),
  "text/perl": Hash("Perl"),
  "text/makefile": Hash("Makefile"),
  "text/yaml": Hash("YAML"),
  "text/dockerfile": Hash("Dockerfile"),
  "text/tcl": Hash("Tcl"),
  "text/hosts": Hash("Hosts"),
  "text/htaccess": Hash(".htaccess"),
  "text/properties": Hash("Java Properties"),
  "text/ini": { name: "INI", line: ";", alt: ["#"] },
  "text/lua": { name: "Lua", line: "--", block: ["--[[", "]]"] },
  "text/sql": { name: "SQL", line: "--", block: ["/*", "*/"] },
  "text/latex": { name: "LaTeX", line: "%" },
  "text/fortran": { name: "Fortran", line: "!" },
  "text/asm": { name: "Assembler", line: ";" },
  "text/asm6502": { name: "Assembler", line: ";" },
  "text/lisp": { name: "Lisp", line: ";", block: ["#|", "|#"] },
  "text/clojure": { name: "Clojure", line: ";" },
  "text/vb": { name: "Visual Basic", line: "'" },
  "text/bat": { name: "Windows Batch", line: "REM", alt: ["::"], ignoreCase: true },
  "text/nsis": { name: "NSIS", line: ";", block: ["/*", "*/"] },
  "text/sas": { name: "SAS", block: ["/*", "*/"] }
};

// Plain text has no comments, but a few kinds of file are shown as plain text and do
var BY_EXTENSION = {
  ps: { name: "PostScript", line: "%" },
  eps: { name: "PostScript", line: "%" }
};

var NO_COMMENTS = {
  "text/json": "JSON files cannot have comments. Choose JSON with Comments from the syntax item in the status bar if this file allows them.",
  "text/csv": "CSV files cannot have comments.",
  "text/bbcode": "BBCode has no comment marks."
};

function extensionOf(fileName) {
  var m = /\.([^.\/\\]+)$/.exec(fileName || "");
  return m ? m[1].toLowerCase() : "";
}

function styleFor(context) {
  var style = STYLES[context.syntax];
  if (!style && context.syntax === "text/plain") style = BY_EXTENSION[extensionOf(context.fileName)];
  if (style) return style;
  if (NO_COMMENTS[context.syntax]) throw new Error(NO_COMMENTS[context.syntax]);
  throw new Error("OcelotEdit does not know how comments are written in " + (context.fileName ? context.fileName : "this file") +
    ". Choose its language from the syntax item in the status bar, then try again.");
}

function isBlank(line) {
  return line.trim() === "";
}

function indentOf(line) {
  return /^[ \t]*/.exec(line)[0];
}

// The longest start that every indent has
function commonIndent(lines) {
  var common = null;
  lines.forEach(function (line) {
    var indent = indentOf(line);
    if (common === null) {
      common = indent;
    } else {
      var i = 0;
      while (i < common.length && i < indent.length && common.charAt(i) === indent.charAt(i)) i++;
      common = common.slice(0, i);
    }
  });
  return common || "";
}

// The line comment mark a line starts with (after its indent), or null
function markerOf(line, style) {
  var body = line.replace(/^[ \t]+/, "");
  var markers = [style.line].concat(style.alt || []);
  for (var i = 0; i < markers.length; i++) {
    var marker = markers[i];
    var start = body.slice(0, marker.length);
    if (style.ignoreCase ? start.toUpperCase() !== marker.toUpperCase() : start !== marker) continue;
    // A mark made of letters (REM) must be a word of its own, so that REMOVE is not taken for a comment
    if (/^[A-Za-z]+$/.test(marker) && /[A-Za-z0-9_]/.test(body.charAt(marker.length))) continue;
    return marker;
  }
  return null;
}

function stripMarker(line, style) {
  var marker = markerOf(line, style);
  var indent = indentOf(line);
  var rest = line.slice(indent.length + marker.length);
  return indent + rest.replace(/^ /, "");
}

// Un/Comment lines. Every line that has something on it is commented, unless they all are commented already, in
// which case the comments come off. Blank lines are left alone. A language without line comments (CSS, HTML...)
// gets its block comment marks around each line.
function toggleLines(text, options, context) {
  var style = styleFor(context);
  var endsWithBreak = text.length > 0 && text.charAt(text.length - 1) === "\n";
  var lines = (endsWithBreak ? text.slice(0, -1) : text).split("\n");
  var filled = lines.filter(function (l) { return !isBlank(l); });
  if (filled.length === 0) return text;

  var result;
  if (style.line) {
    var allCommented = filled.every(function (l) { return markerOf(l, style) !== null; });
    if (allCommented) {
      result = lines.map(function (l) { return isBlank(l) ? l : stripMarker(l, style); });
    } else {
      var at = commonIndent(filled).length; // the marks line up at the shallowest indent
      result = lines.map(function (l) {
        return isBlank(l) ? l : l.slice(0, at) + style.line + " " + l.slice(at);
      });
    }
  } else {
    var open = style.block[0];
    var close = style.block[1];
    var wrapped = function (l) {
      var body = l.trim();
      return body.length >= open.length + close.length && body.indexOf(open) === 0 && body.slice(-close.length) === close;
    };
    if (filled.every(wrapped)) {
      result = lines.map(function (l) {
        if (isBlank(l)) return l;
        var inner = l.trim().slice(open.length, l.trim().length - close.length).replace(/^ /, "").replace(/ $/, "");
        return indentOf(l) + inner;
      });
    } else {
      result = lines.map(function (l) {
        if (isBlank(l)) return l;
        var body = l.trim();
        if (body.indexOf(close) >= 0) throw new Error("A line contains " + close + ", which would end the comment early.");
        return indentOf(l) + open + " " + body + " " + close;
      });
    }
  }
  return result.join("\n") + (endsWithBreak ? "\n" : "");
}

// Un/Comment block. The selected text (or the caret's line) is put between the language's block comment
// marks, or, if it is already between them, taken out. The spaces around the selection stay where they are.
function toggleBlock(text, options, context) {
  var style = styleFor(context);
  if (!style.block) {
    throw new Error(style.name + " has no block comments. Use Un/Comment lines instead.");
  }
  var open = style.block[0];
  var close = style.block[1];
  var lead = /^\s*/.exec(text)[0];
  var core = text.slice(lead.length);
  var trail = /\s*$/.exec(core)[0];
  core = core.slice(0, core.length - trail.length);
  if (core === "") throw new Error("Select the text to comment, or put the caret on a line that has something on it.");

  if (core.length >= open.length + close.length && core.indexOf(open) === 0 && core.slice(-close.length) === close) {
    var inner = core.slice(open.length, core.length - close.length).replace(/^ /, "").replace(/ $/, "");
    return lead + inner + trail;
  }
  if (core.indexOf(close) >= 0) {
    throw new Error("The text contains " + close + ", which would end the comment early. Select less, or comment it by lines.");
  }
  return lead + open + " " + core + " " + close + trail;
}
