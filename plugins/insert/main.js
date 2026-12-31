// Insert
//
// Every function here puts text in the document: at the caret, or in place of the selection. The plugin
// says "mode": "insert" in plugin.json, so a command is given the selection (or an empty string) as `text`
// and what it returns goes where the caret or the selection is. Nothing else in the document changes.
//
// The commands that need a file or folder get it from a "path" field in their dialog: the user picks the
// item in a file chooser, and the plugin is given what the field asks for. A plugin cannot open files itself.
//
// The date and time come from context.now, the time the command was chosen, in the computer's time zone.

var DAYS = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
var MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September",
              "October", "November", "December"];

function pad(n, width) {
  var s = String(n);
  while (s.length < (width || 2)) s = "0" + s;
  return s;
}

function now(context) {
  return new Date(context && typeof context.now === "number" ? context.now : Date.now());
}

// ---------------------------------------------------------------- date and time

function isoDate(d) {
  return pad(d.getFullYear(), 4) + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate());
}

function hoursMinutes(d) {
  return pad(d.getHours()) + ":" + pad(d.getMinutes());
}

function hoursMinutesSeconds(d) {
  return hoursMinutes(d) + ":" + pad(d.getSeconds());
}

// 2026-12-30
function dateShort(text, options, context) {
  return isoDate(now(context));
}

// Wednesday, December 30, 2026
function dateLong(text, options, context) {
  var d = now(context);
  return DAYS[d.getDay()] + ", " + MONTHS[d.getMonth()] + " " + d.getDate() + ", " + d.getFullYear();
}

// 23:42
function timeShort(text, options, context) {
  return hoursMinutes(now(context));
}

// 23:42:07
function timeLong(text, options, context) {
  return hoursMinutesSeconds(now(context));
}

// 2026-12-30 23:42
function timestampShort(text, options, context) {
  var d = now(context);
  return isoDate(d) + " " + hoursMinutes(d);
}

// 2026-12-30T23:42:07-06:00 (ISO 8601, with the time zone's offset from UTC)
function timestampFull(text, options, context) {
  var d = now(context);
  var offset = -d.getTimezoneOffset();
  var sign = offset < 0 ? "-" : "+";
  offset = Math.abs(offset);
  return isoDate(d) + "T" + hoursMinutesSeconds(d) + sign + pad(Math.floor(offset / 60)) + ":" + pad(offset % 60);
}

// ---------------------------------------------------------------- unique identifier

// A random (version 4) UUID such as 3f2b8c1e-9a47-4d6b-8e21-5c0a7d9b4f13. The digits come from
// Math.random, which is fine for telling things apart but not for secrets.
function uniqueIdentifier() {
  var hex = "0123456789abcdef";
  var out = "";
  for (var i = 0; i < 36; i++) {
    if (i === 8 || i === 13 || i === 18 || i === 23) out += "-";
    else if (i === 14) out += "4";
    else if (i === 19) out += hex.charAt(8 + Math.floor(Math.random() * 4));
    else out += hex.charAt(Math.floor(Math.random() * 16));
  }
  return out;
}

// ---------------------------------------------------------------- files and folders

// The text of the file the user picked.
function fileContents(text, options) {
  var file = options.file;
  if (!file) throw new Error("Choose a file.");
  if (file.directory) throw new Error(file.name + " is a folder, not a file.");
  if (file.text === null) throw new Error(file.error || file.name + " cannot be read as text.");
  return file.text;
}

// The path of the file or folder the user picked, in full, its name only, or the folder it is in.
function filePath(text, options) {
  var item = options.item;
  if (!item) throw new Error("Choose a file or folder.");
  if (options.style === "Name only") return item.name;
  if (options.style === "Containing folder") return item.parent;
  return item.path;
}

function readableSize(bytes) {
  if (bytes < 1024) return bytes + " B";
  var units = ["KB", "MB", "GB", "TB"];
  var value = bytes;
  var unit = -1;
  do {
    value /= 1024;
    unit++;
  } while (value >= 1024 && unit < units.length - 1);
  return (value >= 100 ? Math.round(value) : Math.round(value * 10) / 10) + " " + units[unit];
}

// The items in the folder the user picked, one to a line.
function folderListing(text, options) {
  var folder = options.folder;
  if (!folder) throw new Error("Choose a folder.");
  if (!folder.directory) throw new Error(folder.name + " is not a folder.");
  if (folder.error) throw new Error(folder.error);

  var entries = folder.entries.filter(function (e) {
    return (options.folders !== false || !e.directory) && (options.hidden === true || !e.hidden);
  });
  if (entries.length === 0) throw new Error("There is nothing to list in " + folder.name + ".");

  var separator = folder.path.indexOf("\\") >= 0 && folder.path.indexOf("/") < 0 ? "\\" : "/";
  var base = folder.path.charAt(folder.path.length - 1) === separator ? folder.path : folder.path + separator;
  var names = entries.map(function (e) { return e.name + (e.directory ? "/" : ""); });
  var width = names.reduce(function (w, n) { return Math.max(w, n.length); }, 0);

  var lines = entries.map(function (e, i) {
    if (options.format === "Full paths") return base + names[i];
    if (options.format === "Names and sizes") {
      var gap = new Array(width - names[i].length + 3).join(" ");
      return names[i] + gap + (e.directory ? "-" : readableSize(e.size));
    }
    return names[i];
  });
  if (folder.truncated) lines.push("... and more (only the first " + entries.length + " items are listed)");
  return lines.join("\n");
}

// ---------------------------------------------------------------- lorem ipsum

var LOREM = ("lorem ipsum dolor sit amet consectetur adipiscing elit sed do eiusmod tempor incididunt ut labore " +
  "et dolore magna aliqua enim ad minim veniam quis nostrud exercitation ullamco laboris nisi aliquip ex ea " +
  "commodo consequat duis aute irure in reprehenderit voluptate velit esse cillum fugiat nulla pariatur " +
  "excepteur sint occaecat cupidatat non proident sunt culpa qui officia deserunt mollit anim id est laborum").split(" ");

var CLASSIC_SENTENCE = "Lorem ipsum dolor sit amet, consectetur adipiscing elit.";
var CLASSIC_WORDS = ["lorem", "ipsum", "dolor", "sit", "amet", "consectetur", "adipiscing", "elit"];

// The words are chosen by a simple formula (Park-Miller) with a fixed start, so the same request gives the same
// text. Its products stay below 2^53, so the numbers are exact.
function Source() {
  var seed = 20260101;
  this.next = function (n) {
    seed = (seed * 16807) % 2147483647;
    return Math.floor((seed / 2147483647) * n);
  };
  this.word = function () {
    return LOREM[this.next(LOREM.length)];
  };
}

function sentence(source) {
  var count = 6 + source.next(9);
  var words = [];
  for (var i = 0; i < count; i++) words.push(source.word());
  if (count > 9) words[3 + source.next(4)] += ",";
  var text = words.join(" ");
  return text.charAt(0).toUpperCase() + text.slice(1) + ".";
}

function paragraph(source) {
  var count = 4 + source.next(4);
  var sentences = [];
  for (var i = 0; i < count; i++) sentences.push(sentence(source));
  return sentences.join(" ");
}

function loremIpsum(text, options) {
  var count = Math.max(1, Math.floor(options.count || 1));
  var classic = options.classic !== false;
  var source = new Source();
  var out = [];
  var i;
  if (options.unit === "Words") {
    for (i = 0; i < count; i++) out.push(classic && i < CLASSIC_WORDS.length ? CLASSIC_WORDS[i] : source.word());
    return out.join(" ");
  }
  if (options.unit === "Sentences") {
    for (i = 0; i < count; i++) out.push(classic && i === 0 ? CLASSIC_SENTENCE : sentence(source));
    return out.join(" ");
  }
  for (i = 0; i < count; i++) {
    var p = paragraph(source);
    if (classic && i === 0) p = CLASSIC_SENTENCE + " " + p;
    out.push(p);
  }
  return out.join("\n\n");
}

// ---------------------------------------------------------------- emoji

var EMOJI = {
  "smile": "\uD83D\uDE04",
  "grinning": "\uD83D\uDE00",
  "grin": "\uD83D\uDE01",
  "joy": "\uD83D\uDE02",
  "rofl": "\uD83E\uDD23",
  "smiley": "\uD83D\uDE03",
  "laughing": "\uD83D\uDE06",
  "wink": "\uD83D\uDE09",
  "blush": "\uD83D\uDE0A",
  "heart_eyes": "\uD83D\uDE0D",
  "kissing_heart": "\uD83D\uDE18",
  "relaxed": "\u263A\uFE0F",
  "yum": "\uD83D\uDE0B",
  "stuck_out_tongue": "\uD83D\uDE1B",
  "stuck_out_tongue_winking_eye": "\uD83D\uDE1C",
  "sunglasses": "\uD83D\uDE0E",
  "smirk": "\uD83D\uDE0F",
  "neutral_face": "\uD83D\uDE10",
  "expressionless": "\uD83D\uDE11",
  "unamused": "\uD83D\uDE12",
  "roll_eyes": "\uD83D\uDE44",
  "thinking": "\uD83E\uDD14",
  "hushed": "\uD83D\uDE2F",
  "flushed": "\uD83D\uDE33",
  "disappointed": "\uD83D\uDE1E",
  "worried": "\uD83D\uDE1F",
  "angry": "\uD83D\uDE20",
  "rage": "\uD83D\uDE21",
  "cry": "\uD83D\uDE22",
  "sob": "\uD83D\uDE2D",
  "fearful": "\uD83D\uDE28",
  "scream": "\uD83D\uDE31",
  "confounded": "\uD83D\uDE16",
  "sleepy": "\uD83D\uDE2A",
  "sleeping": "\uD83D\uDE34",
  "mask": "\uD83D\uDE37",
  "sweat_smile": "\uD83D\uDE05",
  "sweat": "\uD83D\uDE13",
  "innocent": "\uD83D\uDE07",
  "upside_down_face": "\uD83D\uDE43",
  "slightly_smiling_face": "\uD83D\uDE42",
  "hugs": "\uD83E\uDD17",
  "zipper_mouth_face": "\uD83E\uDD10",
  "nerd_face": "\uD83E\uDD13",
  "partying_face": "\uD83E\uDD73",
  "star_struck": "\uD83E\uDD29",
  "pleading_face": "\uD83E\uDD7A",
  "exploding_head": "\uD83E\uDD2F",
  "cold_face": "\uD83E\uDD76",
  "hot_face": "\uD83E\uDD75",
  "skull": "\uD83D\uDC80",
  "ghost": "\uD83D\uDC7B",
  "alien": "\uD83D\uDC7D",
  "robot": "\uD83E\uDD16",
  "poop": "\uD83D\uDCA9",
  "clown_face": "\uD83E\uDD21",
  "see_no_evil": "\uD83D\uDE48",
  "hear_no_evil": "\uD83D\uDE49",
  "speak_no_evil": "\uD83D\uDE4A",
  "heart": "\u2764\uFE0F",
  "orange_heart": "\uD83E\uDDE1",
  "yellow_heart": "\uD83D\uDC9B",
  "green_heart": "\uD83D\uDC9A",
  "blue_heart": "\uD83D\uDC99",
  "purple_heart": "\uD83D\uDC9C",
  "black_heart": "\uD83D\uDDA4",
  "white_heart": "\uD83E\uDD0D",
  "broken_heart": "\uD83D\uDC94",
  "sparkling_heart": "\uD83D\uDC96",
  "two_hearts": "\uD83D\uDC95",
  "revolving_hearts": "\uD83D\uDC9E",
  "heartbeat": "\uD83D\uDC93",
  "+1": "\uD83D\uDC4D",
  "thumbsup": "\uD83D\uDC4D",
  "-1": "\uD83D\uDC4E",
  "thumbsdown": "\uD83D\uDC4E",
  "ok_hand": "\uD83D\uDC4C",
  "v": "\u270C\uFE0F",
  "crossed_fingers": "\uD83E\uDD1E",
  "metal": "\uD83E\uDD18",
  "wave": "\uD83D\uDC4B",
  "clap": "\uD83D\uDC4F",
  "raised_hands": "\uD83D\uDE4C",
  "pray": "\uD83D\uDE4F",
  "muscle": "\uD83D\uDCAA",
  "point_up": "\u261D\uFE0F",
  "point_down": "\uD83D\uDC47",
  "point_left": "\uD83D\uDC48",
  "point_right": "\uD83D\uDC49",
  "raised_hand": "\u270B",
  "fist": "\u270A",
  "punch": "\uD83D\uDC4A",
  "handshake": "\uD83E\uDD1D",
  "writing_hand": "\u270D\uFE0F",
  "eyes": "\uD83D\uDC40",
  "brain": "\uD83E\uDDE0",
  "tongue": "\uD83D\uDC45",
  "fire": "\uD83D\uDD25",
  "star": "\u2B50",
  "star2": "\uD83C\uDF1F",
  "sparkles": "\u2728",
  "zap": "\u26A1",
  "boom": "\uD83D\uDCA5",
  "tada": "\uD83C\uDF89",
  "confetti_ball": "\uD83C\uDF8A",
  "balloon": "\uD83C\uDF88",
  "gift": "\uD83C\uDF81",
  "trophy": "\uD83C\uDFC6",
  "100": "\uD83D\uDCAF",
  "white_check_mark": "\u2705",
  "heavy_check_mark": "\u2714\uFE0F",
  "x": "\u274C",
  "negative_squared_cross_mark": "\u274E",
  "warning": "\u26A0\uFE0F",
  "no_entry": "\u26D4",
  "no_entry_sign": "\uD83D\uDEAB",
  "question": "\u2753",
  "exclamation": "\u2757",
  "bangbang": "\u203C\uFE0F",
  "interrobang": "\u2049\uFE0F",
  "information_source": "\u2139\uFE0F",
  "arrow_right": "\u27A1\uFE0F",
  "arrow_left": "\u2B05\uFE0F",
  "arrow_up": "\u2B06\uFE0F",
  "arrow_down": "\u2B07\uFE0F",
  "arrows_counterclockwise": "\uD83D\uDD04",
  "recycle": "\u267B\uFE0F",
  "construction": "\uD83D\uDEA7",
  "rotating_light": "\uD83D\uDEA8",
  "checkered_flag": "\uD83C\uDFC1",
  "triangular_flag_on_post": "\uD83D\uDEA9",
  "crown": "\uD83D\uDC51",
  "gem": "\uD83D\uDC8E",
  "moneybag": "\uD83D\uDCB0",
  "dollar": "\uD83D\uDCB5",
  "credit_card": "\uD83D\uDCB3",
  "shopping_cart": "\uD83D\uDED2",
  "lock": "\uD83D\uDD12",
  "unlock": "\uD83D\uDD13",
  "key": "\uD83D\uDD11",
  "bell": "\uD83D\uDD14",
  "mute": "\uD83D\uDD07",
  "bulb": "\uD83D\uDCA1",
  "mag": "\uD83D\uDD0D",
  "link": "\uD83D\uDD17",
  "paperclip": "\uD83D\uDCCE",
  "pushpin": "\uD83D\uDCCC",
  "memo": "\uD83D\uDCDD",
  "pencil2": "\u270F\uFE0F",
  "book": "\uD83D\uDCD6",
  "books": "\uD83D\uDCDA",
  "bookmark": "\uD83D\uDD16",
  "clipboard": "\uD83D\uDCCB",
  "calendar": "\uD83D\uDCC5",
  "chart_with_upwards_trend": "\uD83D\uDCC8",
  "chart_with_downwards_trend": "\uD83D\uDCC9",
  "bar_chart": "\uD83D\uDCCA",
  "package": "\uD83D\uDCE6",
  "email": "\uD83D\uDCE7",
  "envelope": "\u2709\uFE0F",
  "inbox_tray": "\uD83D\uDCE5",
  "outbox_tray": "\uD83D\uDCE4",
  "mailbox": "\uD83D\uDCEB",
  "phone": "\u260E\uFE0F",
  "iphone": "\uD83D\uDCF1",
  "computer": "\uD83D\uDCBB",
  "desktop_computer": "\uD83D\uDDA5\uFE0F",
  "keyboard": "\u2328\uFE0F",
  "floppy_disk": "\uD83D\uDCBE",
  "cd": "\uD83D\uDCBF",
  "camera": "\uD83D\uDCF7",
  "tv": "\uD83D\uDCFA",
  "movie_camera": "\uD83C\uDFA5",
  "microphone": "\uD83C\uDFA4",
  "headphones": "\uD83C\uDFA7",
  "hourglass": "\u231B",
  "watch": "\u231A",
  "alarm_clock": "\u23F0",
  "stopwatch": "\u23F1\uFE0F",
  "hammer": "\uD83D\uDD28",
  "wrench": "\uD83D\uDD27",
  "gear": "\u2699\uFE0F",
  "nut_and_bolt": "\uD83D\uDD29",
  "toolbox": "\uD83E\uDDF0",
  "shield": "\uD83D\uDEE1\uFE0F",
  "bomb": "\uD83D\uDCA3",
  "label": "\uD83C\uDFF7\uFE0F",
  "scroll": "\uD83D\uDCDC",
  "page_facing_up": "\uD83D\uDCC4",
  "file_folder": "\uD83D\uDCC1",
  "open_file_folder": "\uD83D\uDCC2",
  "wastebasket": "\uD83D\uDDD1\uFE0F",
  "scissors": "\u2702\uFE0F",
  "rocket": "\uD83D\uDE80",
  "airplane": "\u2708\uFE0F",
  "car": "\uD83D\uDE97",
  "bike": "\uD83D\uDEB2",
  "ship": "\uD83D\uDEA2",
  "house": "\uD83C\uDFE0",
  "office": "\uD83C\uDFE2",
  "bug": "\uD83D\uDC1B",
  "beetle": "\uD83D\uDC1E",
  "ant": "\uD83D\uDC1C",
  "bee": "\uD83D\uDC1D",
  "butterfly": "\uD83E\uDD8B",
  "snail": "\uD83D\uDC0C",
  "turtle": "\uD83D\uDC22",
  "snake": "\uD83D\uDC0D",
  "lizard": "\uD83E\uDD8E",
  "octopus": "\uD83D\uDC19",
  "crab": "\uD83E\uDD80",
  "fish": "\uD83D\uDC1F",
  "whale": "\uD83D\uDC33",
  "dolphin": "\uD83D\uDC2C",
  "cat": "\uD83D\uDC31",
  "cat2": "\uD83D\uDC08",
  "dog": "\uD83D\uDC36",
  "dog2": "\uD83D\uDC15",
  "mouse": "\uD83D\uDC2D",
  "rabbit": "\uD83D\uDC30",
  "fox_face": "\uD83E\uDD8A",
  "bear": "\uD83D\uDC3B",
  "panda_face": "\uD83D\uDC3C",
  "koala": "\uD83D\uDC28",
  "tiger": "\uD83D\uDC2F",
  "lion": "\uD83E\uDD81",
  "cow": "\uD83D\uDC2E",
  "pig": "\uD83D\uDC37",
  "monkey": "\uD83D\uDC12",
  "chicken": "\uD83D\uDC14",
  "penguin": "\uD83D\uDC27",
  "bird": "\uD83D\uDC26",
  "eagle": "\uD83E\uDD85",
  "owl": "\uD83E\uDD89",
  "unicorn": "\uD83E\uDD84",
  "horse": "\uD83D\uDC34",
  "elephant": "\uD83D\uDC18",
  "sunny": "\u2600\uFE0F",
  "cloud": "\u2601\uFE0F",
  "umbrella": "\u2614",
  "snowflake": "\u2744\uFE0F",
  "rainbow": "\uD83C\uDF08",
  "ocean": "\uD83C\uDF0A",
  "earth_americas": "\uD83C\uDF0E",
  "earth_africa": "\uD83C\uDF0D",
  "earth_asia": "\uD83C\uDF0F",
  "full_moon": "\uD83C\uDF15",
  "new_moon": "\uD83C\uDF11",
  "moon": "\uD83C\uDF19",
  "seedling": "\uD83C\uDF31",
  "evergreen_tree": "\uD83C\uDF32",
  "deciduous_tree": "\uD83C\uDF33",
  "palm_tree": "\uD83C\uDF34",
  "cactus": "\uD83C\uDF35",
  "tulip": "\uD83C\uDF37",
  "rose": "\uD83C\uDF39",
  "sunflower": "\uD83C\uDF3B",
  "four_leaf_clover": "\uD83C\uDF40",
  "maple_leaf": "\uD83C\uDF41",
  "mushroom": "\uD83C\uDF44",
  "apple": "\uD83C\uDF4E",
  "green_apple": "\uD83C\uDF4F",
  "banana": "\uD83C\uDF4C",
  "grapes": "\uD83C\uDF47",
  "strawberry": "\uD83C\uDF53",
  "cherries": "\uD83C\uDF52",
  "peach": "\uD83C\uDF51",
  "lemon": "\uD83C\uDF4B",
  "watermelon": "\uD83C\uDF49",
  "pineapple": "\uD83C\uDF4D",
  "avocado": "\uD83E\uDD51",
  "tomato": "\uD83C\uDF45",
  "carrot": "\uD83E\uDD55",
  "corn": "\uD83C\uDF3D",
  "hot_pepper": "\uD83C\uDF36\uFE0F",
  "pizza": "\uD83C\uDF55",
  "hamburger": "\uD83C\uDF54",
  "fries": "\uD83C\uDF5F",
  "hotdog": "\uD83C\uDF2D",
  "taco": "\uD83C\uDF2E",
  "burrito": "\uD83C\uDF2F",
  "sushi": "\uD83C\uDF63",
  "ramen": "\uD83C\uDF5C",
  "spaghetti": "\uD83C\uDF5D",
  "bread": "\uD83C\uDF5E",
  "cheese": "\uD83E\uDDC0",
  "egg": "\uD83E\uDD5A",
  "bacon": "\uD83E\uDD53",
  "cake": "\uD83C\uDF70",
  "birthday": "\uD83C\uDF82",
  "cookie": "\uD83C\uDF6A",
  "doughnut": "\uD83C\uDF69",
  "ice_cream": "\uD83C\uDF68",
  "chocolate_bar": "\uD83C\uDF6B",
  "candy": "\uD83C\uDF6C",
  "popcorn": "\uD83C\uDF7F",
  "coffee": "\u2615",
  "tea": "\uD83C\uDF75",
  "beer": "\uD83C\uDF7A",
  "beers": "\uD83C\uDF7B",
  "wine_glass": "\uD83C\uDF77",
  "cocktail": "\uD83C\uDF78",
  "champagne": "\uD83C\uDF7E",
  "milk_glass": "\uD83E\uDD5B",
  "soccer": "\u26BD",
  "basketball": "\uD83C\uDFC0",
  "football": "\uD83C\uDFC8",
  "baseball": "\u26BE",
  "tennis": "\uD83C\uDFBE",
  "video_game": "\uD83C\uDFAE",
  "dart": "\uD83C\uDFAF",
  "game_die": "\uD83C\uDFB2",
  "jigsaw": "\uD83E\uDDE9",
  "art": "\uD83C\uDFA8",
  "musical_note": "\uD83C\uDFB5",
  "notes": "\uD83C\uDFB6",
  "guitar": "\uD83C\uDFB8"
};

function has(name) {
  return Object.prototype.hasOwnProperty.call(EMOJI, name);
}

// The emoji for each name in the text. A name may have colons around it (:tada:). A name that is only a part
// of one name works when it fits one emoji; otherwise the error lists the ones it could be.
function emoji(text, options) {
  var names = String(options.shortcode || "").toLowerCase().split(/[\s,]+/).map(function (n) {
    return n.replace(/^:+|:+$/g, "");
  }).filter(function (n) { return n.length > 0; });
  if (names.length === 0) throw new Error("Type the name of an emoji.");

  var all = Object.keys(EMOJI).sort();
  return names.map(function (name) {
    if (has(name)) return EMOJI[name];
    var starting = all.filter(function (k) { return k.indexOf(name) === 0; });
    var matches = starting.length > 0 ? starting : all.filter(function (k) { return k.indexOf(name) >= 0; });
    if (matches.length === 1) return EMOJI[matches[0]];
    if (matches.length === 0) throw new Error("There is no emoji called \"" + name + "\".");
    var shown = matches.slice(0, 8).map(function (k) { return ":" + k + ":"; }).join(" ");
    throw new Error("\"" + name + "\" fits " + matches.length + " emoji: " + shown + (matches.length > 8 ? " ..." : "") + ". Type more of the name.");
  }).join("");
}
