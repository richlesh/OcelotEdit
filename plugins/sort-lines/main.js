// Sort Lines
//
// sortLines(text, options, context) returns the lines of text in sorted order.
//   options.order                   "Ascending" or "Descending"
//   options.numeric                 sort by the number at the start of each line
//   options.ignoreLeadingWhitespace leading spaces and tabs do not count
//   options.caseSensitive           capitals and small letters differ
//
// Text is compared by UTF-16 code unit, so the result is the same on every computer.
// Lines that compare equal keep their original order.

function sortLines(text, options) {
  var descending = options.order === "Descending";
  var numeric = options.numeric === true;
  var ignoreLeading = options.ignoreLeadingWhitespace === true;
  var caseSensitive = options.caseSensitive === true;
  var sign = descending ? -1 : 1;

  // A final line break belongs to the last line. Take it off, and put it back after sorting.
  var endsWithBreak = text.length > 0 && text.charAt(text.length - 1) === "\n";
  var body = endsWithBreak ? text.slice(0, -1) : text;

  var items = body.split("\n").map(function (line, index) {
    var key = ignoreLeading ? line.replace(/^[ \t]+/, "") : line;
    if (!caseSensitive) key = key.toLowerCase();
    var number = null;
    if (numeric) {
      var match = /^\s*([+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?)/.exec(line);
      if (match) number = parseFloat(match[1]);
    }
    return { line: line, key: key, number: number, index: index };
  });

  items.sort(function (a, b) {
    if (numeric) {
      var aHas = a.number !== null;
      var bHas = b.number !== null;
      // Lines with a number come first, whichever way the sort goes
      if (aHas !== bHas) return aHas ? -1 : 1;
      if (aHas && a.number !== b.number) return a.number < b.number ? -sign : sign;
    }
    if (a.key !== b.key) return a.key < b.key ? -sign : sign;
    return a.index - b.index;
  });

  var sorted = items.map(function (item) { return item.line; }).join("\n");
  return endsWithBreak ? sorted + "\n" : sorted;
}
