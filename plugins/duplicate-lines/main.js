// Duplicate Lines
//
// removeDuplicateLines(text, options) removes every line that equals the one before it. Only neighbors count:
// the same line in two places, with something between, stays in both. Lines are compared as they are, with
// capitals and small letters different, unless options.leading or options.trailing say to leave out the
// whitespace at the start or the end of each line. options.blank removes blank lines before anything else.

function removeDuplicateLines(text, options) {
  var endsWithBreak = text.length > 0 && text.charAt(text.length - 1) === "\n";
  var lines = (endsWithBreak ? text.slice(0, -1) : text).split("\n");

  if (options.blank === true) {
    lines = lines.filter(function (line) { return line.trim() !== ""; });
  }

  function key(line) {
    if (options.leading === true) line = line.replace(/^\s+/, "");
    if (options.trailing === true) line = line.replace(/\s+$/, "");
    return line;
  }

  var kept = [];
  var previous = null;
  lines.forEach(function (line) {
    var k = key(line);
    if (previous !== null && k === previous) return;
    kept.push(line);
    previous = k;
  });
  return kept.join("\n") + (endsWithBreak && kept.length > 0 ? "\n" : "");
}
