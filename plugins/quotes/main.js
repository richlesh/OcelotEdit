// Quotes
//
// educate(text)    straight quotes become typesetter's quotes: " becomes a left or right double quote and ' a left
//                  single quote or a right single quote (which is also the apostrophe). Quotes that are curly
//                  already are left as they are, so running it again changes nothing.
// straighten(text) every curly quote becomes the straight one: both double quotes (and the low double quote) become
//                  ", and all single quotes (and the low single quote) become '.
//
// The quotes in `code` (between backticks), in fenced code blocks, and inside <tags> are left straight.

var LEFT_DOUBLE = "\u201c";
var RIGHT_DOUBLE = "\u201d";
var LEFT_SINGLE = "\u2018";
var RIGHT_SINGLE = "\u2019";

// A quote opens when it comes at the start, after a space, after an opening bracket or a dash, or after another
// opening quote. Anywhere else (after a letter, a digit, a full stop...) it closes.
var OPENS_AFTER = "([{<\u2014\u2013\u2012\u2015\u201c\u2018\u00ab\u2039";

function opensAfter(previous) {
  return previous === "" || /\s/.test(previous) || OPENS_AFTER.indexOf(previous) >= 0;
}

// 'tis 'twas 'til 'cause 'em 'n' and decades such as '90s begin with an apostrophe, not an opening quote
var ELISION = /^(?:tis|twas|twere|twill|til|cause|em|n)(?![A-Za-z])|^\d\ds(?![A-Za-z])/i;

// The places not to touch, as a list of [start, end, kind] where kind is "open" for a tag that opens something or stands
// alone, "close" for a closing tag, and "code" for fenced code and `code`
function protectedRanges(text) {
  var ranges = [];
  var pattern = /```[\s\S]*?```|~~~[\s\S]*?~~~|`[^`\n]*`|<\/?[A-Za-z!?][^>\n]*>/g;
  var m;
  while ((m = pattern.exec(text)) !== null) {
    var kind = m[0].charAt(0) === "<" ? (m[0].charAt(1) === "/" ? "close" : "open") : "code";
    ranges.push([m.index, m.index + m[0].length, kind]);
    if (m[0].length === 0) pattern.lastIndex++;
  }
  return ranges;
}

function educate(text) {
  var ranges = protectedRanges(text);
  var r = 0;
  var out = "";
  for (var i = 0; i < text.length; i++) {
    while (r < ranges.length && ranges[r][1] <= i) r++;
    var ch = text.charAt(i);
    var inside = r < ranges.length && ranges[r][0] <= i;
    if (inside || (ch !== '"' && ch !== "'")) {
      out += ch;
      continue;
    }
    // A quote right after a tag that opens something (<p>"...) opens; right after a closing tag or code it closes
    var before = r > 0 && ranges[r - 1][1] === i ? ranges[r - 1][2] : null;
    var previous = out.length > 0 ? out.charAt(out.length - 1) : "";
    var opens = before !== null ? before === "open" : opensAfter(previous);
    if (ch === '"') {
      out += opens ? LEFT_DOUBLE : RIGHT_DOUBLE;
    } else if (opens && !ELISION.test(text.slice(i + 1))) {
      out += LEFT_SINGLE;
    } else {
      out += RIGHT_SINGLE;
    }
  }
  return out;
}

function straighten(text) {
  return text.replace(/[\u201c\u201d\u201e\u201f]/g, '"').replace(/[\u2018\u2019\u201a\u201b]/g, "'");
}
