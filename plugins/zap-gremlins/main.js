// Zap Gremlins
//
// zapGremlins(text, options) finds the kinds of character options asks for and deals with each one as options.action says.
//
//   options.nonAscii   every character above 127: accented letters, curly quotes, dashes, emoji, non-breaking spaces...
//   options.control    the control codes 1-31 other than tab, line feed and carriage return, DEL (127), and 128-159
//   options.nul        the null character (0)
//
//   options.action     "Delete"
//                      "Replace with ASCII equivalent"       e -> e, curly quotes -> straight, an em dash -> --.
//                                                            A character with no equivalent (an emoji) is left alone.
//                      "Replace with character(s)"           options.characters, for each character found
//                      "Replace with HTML hex entity"        &#xE9;
//                      "Replace with HTML named entity"      &eacute;  (a character with no name gets the hex entity)

var ASCII = {
  "\u00A0": " ", "\u2002": " ", "\u2003": " ", "\u2004": " ", "\u2005": " ", "\u2006": " ", "\u2007": " ",
  "\u2008": " ", "\u2009": " ", "\u200A": " ", "\u202F": " ", "\u205F": " ", "\u3000": " ",
  "\u00AD": "", "\u200B": "", "\u200C": "", "\u200D": "", "\u2060": "", "\uFEFF": "",
  "\u2018": "'", "\u2019": "'", "\u201A": ",", "\u201B": "'", "\u201C": '"', "\u201D": '"', "\u201E": '"', "\u201F": '"',
  "\u2039": "<", "\u203A": ">", "\u00AB": "<<", "\u00BB": ">>",
  "\u2010": "-", "\u2011": "-", "\u2012": "-", "\u2013": "-", "\u2014": "--", "\u2015": "--", "\u2212": "-",
  "\u2026": "...", "\u2022": "*", "\u00B7": ".", "\u2020": "+", "\u2021": "++",
  "\u00A9": "(c)", "\u00AE": "(R)", "\u2122": "(TM)",
  "\u00D7": "x", "\u00F7": "/", "\u00B1": "+/-", "\u00BC": "1/4", "\u00BD": "1/2", "\u00BE": "3/4",
  "\u2264": "<=", "\u2265": ">=", "\u2260": "!=", "\u2190": "<-", "\u2192": "->", "\u2194": "<->",
  "\u20AC": "EUR", "\u00A3": "GBP", "\u00A5": "JPY", "\u00A2": "c",
  "\u00A1": "!", "\u00BF": "?",
  "\u00DF": "ss", "\u00C6": "AE", "\u00E6": "ae", "\u0152": "OE", "\u0153": "oe",
  "\u00D8": "O", "\u00F8": "o", "\u0141": "L", "\u0142": "l", "\u0110": "D", "\u0111": "d", "\u00D0": "D", "\u00F0": "d",
  "\u00DE": "Th", "\u00FE": "th", "\u0131": "i", "\u0126": "H", "\u0127": "h",
  "\u000B": " ", "\u000C": " ", "\u0085": "\n", "\u2028": "\n", "\u2029": "\n"
};

// The names of the characters from U+00A0 to U+00FF, in order, and some others
var LATIN1 = ("nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn sup2 sup3 acute " +
  "micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil " +
  "Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute " +
  "Ucirc Uuml Yacute THORN szlig agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute " +
  "icirc iuml eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml").split(" ");

var NAMED = {
  338: "OElig", 339: "oelig", 352: "Scaron", 353: "scaron", 376: "Yuml", 402: "fnof", 710: "circ", 732: "tilde",
  8194: "ensp", 8195: "emsp", 8201: "thinsp", 8204: "zwnj", 8205: "zwj", 8206: "lrm", 8207: "rlm",
  8211: "ndash", 8212: "mdash", 8216: "lsquo", 8217: "rsquo", 8218: "sbquo", 8220: "ldquo", 8221: "rdquo", 8222: "bdquo",
  8224: "dagger", 8225: "Dagger", 8226: "bull", 8230: "hellip", 8240: "permil", 8242: "prime", 8243: "Prime",
  8249: "lsaquo", 8250: "rsaquo", 8364: "euro", 8482: "trade", 8592: "larr", 8593: "uarr", 8594: "rarr", 8595: "darr",
  8596: "harr", 8722: "minus", 8800: "ne", 8804: "le", 8805: "ge", 8734: "infin"
};

function hexEntity(cp) {
  return "&#x" + cp.toString(16).toUpperCase() + ";";
}

function namedEntity(cp) {
  var name = cp >= 0xA0 && cp <= 0xFF ? LATIN1[cp - 0xA0] : NAMED[cp];
  return name ? "&" + name + ";" : hexEntity(cp);
}

function isAscii(text) {
  return /^[\x00-\x7F]*$/.test(text);
}

// The plain ASCII for a character, or the character itself if there is none
function asciiFor(ch) {
  if (Object.prototype.hasOwnProperty.call(ASCII, ch)) return ASCII[ch];
  if (/^[\u0300-\u036F]$/.test(ch)) return ""; // a mark that goes on the letter before it
  // An accented letter is a letter and a mark; take the mark off
  var plain = ch.normalize("NFD").replace(/[\u0300-\u036F]/g, "");
  return plain.length > 0 && isAscii(plain) ? plain : ch;
}

function isGremlin(cp, options) {
  if (cp === 0) return options.nul === true;
  var control = (cp < 32 && cp !== 9 && cp !== 10 && cp !== 13) || cp === 127 || (cp >= 128 && cp <= 159);
  return (options.control === true && control) || (options.nonAscii === true && cp > 127);
}

function zapGremlins(text, options) {
  if (options.nonAscii !== true && options.control !== true && options.nul !== true) {
    throw new Error("Choose at least one kind of character to search for.");
  }
  var action = options.action || "Delete";
  var characters = options.characters === undefined || options.characters === null ? "" : String(options.characters);
  if (action === "Replace with character(s)" && characters === "") {
    throw new Error("Type the character(s) to replace them with, or choose Delete.");
  }
  var out = "";
  for (var ch of text) {
    var cp = ch.codePointAt(0);
    if (!isGremlin(cp, options)) {
      out += ch;
    } else if (action === "Replace with ASCII equivalent") {
      out += asciiFor(ch);
    } else if (action === "Replace with character(s)") {
      out += characters;
    } else if (action === "Replace with HTML hex entity") {
      out += hexEntity(cp);
    } else if (action === "Replace with HTML named entity") {
      out += namedEntity(cp);
    } // Delete: nothing is added
  }
  return out;
}
