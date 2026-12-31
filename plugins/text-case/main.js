// Text Case
//
// Each function takes the text and returns it with the case changed.

function upperCase(text) {
  return text.toUpperCase();
}

function lowerCase(text) {
  return text.toLowerCase();
}

// The first character of a text, as a whole character (a letter outside the basic range is one character).
function firstCharacter(text) {
  for (var c of text) return c;
  return "";
}

// ---------------------------------------------------------------- capitalize lines

// What may come before the first letter of a line without being part of the sentence: indentation, a list
// marker (-, *, +, > or a bullet, or a number such as 3. or 3)), and opening quotes or brackets.
var LINE_LEAD = /^(\s*(?:[-*+>\u2022]\s+)*(?:\d+[.)]\s+)?["'(\[{\u201c\u2018]*)/;

// Capitalize lines: the first letter of every line becomes a capital. Nothing else changes.
function capitalizeLines(text) {
  return text.split("\n").map(function (line) {
    var lead = LINE_LEAD.exec(line)[0];
    var rest = line.slice(lead.length);
    if (rest === "") return line;
    var first = firstCharacter(rest);
    return lead + first.toUpperCase() + rest.slice(first.length);
  }).join("\n");
}

// ---------------------------------------------------------------- capitalize sentences

var OPENERS = "\"'([{\u201c\u2018\u00bf\u00a1";
var CLOSERS = "\"')]}\u201d\u2019";
// A period after these does not end a sentence
var ABBREVIATIONS = { mr: 1, mrs: 1, ms: 1, dr: 1, prof: 1, sr: 1, jr: 1, vs: 1, "e.g": 1, "i.e": 1, cf: 1 };

function isAbbreviation(word) {
  var w = word.replace(/^[^A-Za-z]+/, "").toLowerCase();
  return ABBREVIATIONS[w] === 1 || /^[a-z]$/.test(w); // Dr.  e.g.  and an initial such as the J in J. K. Rowling
}

// Capitalize sentences: the first letter of the text, of every paragraph, and of every sentence becomes a
// capital. A sentence ends with . ! ? or an ellipsis, then any closing quotes or brackets, then a space or line
// break. Nothing else changes, so words that are already capitals stay capitals.
function capitalizeSentences(text) {
  var out = "";
  var capitalize = true; // the next letter starts a sentence
  var ended = false;     // a sentence end was just seen
  var newlines = 0;
  var word = "";
  for (var ch of text) {
    if (/\s/.test(ch)) {
      if (ended) {
        capitalize = true;
        ended = false;
      }
      if (ch === "\n" && ++newlines >= 2) capitalize = true; // a blank line starts a paragraph
      word = "";
      out += ch;
      continue;
    }
    newlines = 0;
    if (capitalize) {
      if (OPENERS.indexOf(ch) >= 0) {
        out += ch;
        continue;
      }
      out += ch.toUpperCase();
      capitalize = false;
      ended = false;
      word = ch;
      continue;
    }
    if (".!?\u2026".indexOf(ch) >= 0) {
      ended = !(ch === "." && isAbbreviation(word));
      word += ch;
      out += ch;
      continue;
    }
    if (ended && CLOSERS.indexOf(ch) >= 0) {
      out += ch;
      continue;
    }
    ended = false;
    word += ch;
    out += ch;
  }
  return out;
}

// ---------------------------------------------------------------- title case

// Title Case: a capital letter at the start of every word and small letters after it.
// A word starts after a space, a hyphen or a dash, or after an opening bracket or double quote.
// An apostrophe inside a word does not start a new one: "don't" becomes "Don't".
function titleCase(text) {
  var startsWord = true;
  var out = "";
  // for...of steps through whole characters, so letters outside the basic range are handled too
  for (var ch of text.toLowerCase()) {
    if (/[\s\-\u2013\u2014(\[{"\u201c]/.test(ch)) {
      startsWord = true;
      out += ch;
    } else if (startsWord) {
      startsWord = false;
      out += ch.toUpperCase();
    } else {
      out += ch;
    }
  }
  return out;
}
