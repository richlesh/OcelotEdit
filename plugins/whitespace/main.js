// Whitespace
//
// spacesToTabs(text, options)       options.width is the spaces per tab (1-16). With options.leadingOnly (the default)
//                                   only the indentation of each line is changed: its spaces and tabs are written again
//                                   with as many tabs as fit and the rest as spaces. Without it, every run of two or
//                                   more spaces in a line that reaches a tab stop becomes tabs.
// tabsToSpaces(text, options)       every tab becomes the spaces that take the text to the next tab stop. With
//                                   options.leadingOnly only the tabs in the indentation are changed.
// stripTrailingWhitespace(text)     takes the spaces and tabs off the end of every line.
//
// A tab stop is every `width` columns from the start of the line.

function tabWidth(options) {
  var w = Math.round(Number(options.width));
  return isFinite(w) ? Math.max(1, Math.min(16, w)) : 4;
}

function spaces(n) {
  return n > 0 ? " ".repeat(n) : "";
}

function nextStop(column, width) {
  return (Math.floor(column / width) + 1) * width;
}

function eachLine(text, change) {
  return text.split("\n").map(change).join("\n");
}

// How far across the whitespace at the start of the line reaches
function indentWidth(indent, width) {
  var column = 0;
  for (var i = 0; i < indent.length; i++) column = indent.charAt(i) === "\t" ? nextStop(column, width) : column + 1;
  return column;
}

function spacesToTabs(text, options) {
  var width = tabWidth(options);
  var leadingOnly = options.leadingOnly !== false;
  return eachLine(text, function (line) {
    if (leadingOnly) {
      var indent = /^[ \t]*/.exec(line)[0];
      if (indent === "") return line;
      var columns = indentWidth(indent, width);
      return "\t".repeat(Math.floor(columns / width)) + spaces(columns % width) + line.slice(indent.length);
    }
    var out = "";
    var column = 0;
    var i = 0;
    while (i < line.length) {
      var ch = line.charAt(i);
      if (ch === " ") {
        var j = i;
        while (j < line.length && line.charAt(j) === " ") j++;
        var end = column + (j - i);
        var at = column;
        if (j - i >= 2) {
          // a tab for each tab stop the run reaches
          for (var stop = nextStop(at, width); stop <= end; stop += width) {
            out += "\t";
            at = stop;
          }
        }
        out += spaces(end - at);
        column = end;
        i = j;
      } else {
        out += ch;
        column = ch === "\t" ? nextStop(column, width) : column + 1;
        i++;
      }
    }
    return out;
  });
}

function tabsToSpaces(text, options) {
  var width = tabWidth(options);
  var leadingOnly = options.leadingOnly === true;
  return eachLine(text, function (line) {
    var limit = leadingOnly ? /^[ \t]*/.exec(line)[0].length : line.length;
    var out = "";
    var column = 0;
    for (var i = 0; i < line.length; i++) {
      var ch = line.charAt(i);
      if (ch === "\t" && i < limit) {
        var stop = nextStop(column, width);
        out += spaces(stop - column);
        column = stop;
      } else {
        out += ch;
        column = ch === "\t" ? nextStop(column, width) : column + 1;
      }
    }
    return out;
  });
}

function stripTrailingWhitespace(text) {
  return eachLine(text, function (line) {
    return line.replace(/[ \t\v\f]+$/, "");
  });
}
