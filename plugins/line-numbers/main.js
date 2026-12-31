// Line Numbers
//
// addNumbers(text, options)  puts a number in front of every line, blank lines included, so that a number is
//                            where its line is. options.start is the first number, options.increment the step, and
//                            options.after the characters that follow each number (\t is a tab).
// removeNumbers(text)        takes the number, and the separator after it, off the front of every line.

function lines(text) {
  var endsWithBreak = text.length > 0 && text.charAt(text.length - 1) === "\n";
  return { list: (endsWithBreak ? text.slice(0, -1) : text).split("\n"), endsWithBreak: endsWithBreak };
}

function whole(value, fallback) {
  var n = Math.round(Number(value));
  return isFinite(n) ? n : fallback;
}

function addNumbers(text, options) {
  var start = whole(options.start, 1);
  var increment = whole(options.increment, 1);
  var after = String(options.after === undefined || options.after === null ? "" : options.after).replace(/\\t/g, "\t");
  var parts = lines(text);
  var out = parts.list.map(function (line, i) {
    return String(start + i * increment) + after + line;
  });
  return out.join("\n") + (parts.endsWithBreak ? "\n" : "");
}

// A line number: optional spaces, the digits (a minus sign too), and then one of . : ; ) ] | > , - with spaces
// around it, or a single space or tab
var NUMBERED = /^ *(-?\d+)(?:[ \t]*[.:;)\]|>,\u2013\u2014-][ \t]?|[ \t])?/;

function removeNumbers(text) {
  var parts = lines(text);
  var previous = null;
  var direction = 0;
  var numbered = 0;
  var stripped = parts.list.map(function (line) {
    if (line.trim() === "") return "";
    var m = NUMBERED.exec(line);
    if (m === null) throw new Error("Not every line starts with a line number, so nothing was removed.");
    var n = Number(m[1]);
    if (previous !== null) {
      var step = n > previous ? 1 : n < previous ? -1 : 0;
      // Line numbers go steadily up (or down). Something like a date at the start of every line does not.
      if (step === 0 || (direction !== 0 && step !== direction)) {
        throw new Error("The numbers at the start of the lines do not go up (or down) in order, so they do not look like line numbers. Nothing was removed.");
      }
      direction = step;
    }
    previous = n;
    numbered++;
    return line.slice(m[0].length);
  });
  if (numbered === 0) return text;
  return stripped.join("\n") + (parts.endsWithBreak ? "\n" : "");
}
