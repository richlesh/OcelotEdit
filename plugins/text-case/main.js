// Text Case
//
// Each function takes the text and returns it with the case changed.

function upperCase(text) {
  return text.toUpperCase();
}

function lowerCase(text) {
  return text.toLowerCase();
}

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
