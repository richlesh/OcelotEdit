// Line Wrap
//
// wrap(text, options)  breaks lines longer than options.width at spaces. A continuation line keeps the
//                      indentation of the line it came from. A tab counts as one character.
// unwrap(text)         joins the lines of each paragraph into one line, with single spaces between
//                      them. Blank lines separate paragraphs and are kept.

function wrap(text, options) {
  var width = Math.max(1, Math.floor(options.width || 80));
  return text.split("\n").map(function (line) { return wrapLine(line, width); }).join("\n");
}

function wrapLine(line, width) {
  if (line.length <= width) return line;
  var indent = /^[ \t]*/.exec(line)[0];
  var words = line.trim().split(/[ \t]+/);
  var lines = [];
  var current = null;
  words.forEach(function (word) {
    if (current === null) {
      current = indent + word;
    } else if ((current + " " + word).length <= width) {
      current += " " + word;
    } else {
      lines.push(current);
      current = indent + word;
    }
  });
  lines.push(current);
  return lines.join("\n");
}

function unwrap(text) {
  var out = [];
  var paragraph = null;
  text.split("\n").forEach(function (line) {
    if (line.trim() === "") {
      if (paragraph !== null) {
        out.push(paragraph);
        paragraph = null;
      }
      out.push(line);
    } else if (paragraph === null) {
      paragraph = line.replace(/[ \t]+$/, "");
    } else {
      paragraph += " " + line.trim();
    }
  });
  if (paragraph !== null) out.push(paragraph);
  return out.join("\n");
}
