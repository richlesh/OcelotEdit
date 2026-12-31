# PLAN: HEIC/HEIF/AVIF and JPEG 2000 preview via external converters

## Goal (user-approved "option A")
Show HEIC/HEIF and JPEG 2000 (jp2/j2k/jpf/jpx/j2c) images by calling an EXTERNAL converter, modelled on
`preview/Ghostscript.java`: not bundled; found on PATH and usual folders (Homebrew, MacPorts, Program Files);
optional path override in Settings; time limit; no shell; temp output deleted; install hint in the preview pane
when no tool is found. TwelveMonkeys has no HEIC/JP2 readers, so `ImageLoader` currently fails on them.
Design: `preview/ExternalImageDecoder.java` sniffs magic bytes (ISO-BMFF `ftyp` brands heic/heix/hevc/mif1/msf1/heif
= HEIC/HEIF, avif/avis = AVIF; JP2 box `0000000C6A5020200D0A870A`; raw J2K `FF4FFF51`), tries converters in order,
converts to PNG, feeds to `ImageLoader.load` (size limits still apply).
Tool order: macOS `sips` (verify AVIF, else skip); any OS ImageMagick (`magick`, `convert`, `-auto-orient`);
`heif-convert` (HEIC/HEIF/AVIF); `opj_decompress` (JP2/J2K). Windows: also ImageMagick in Program Files; hint says the
Store's "HEIF Image Extensions" are not used (no WIC). Respect EXIF orientation; verify heif-convert is not double-rotated.
Bytes from memory -> temp file with restrictive name, delete in finally. No disk cache. User-visible install hints
(HEIC: sips/ImageMagick/libheif; JP2: openjpeg). Settings entry beside Ghostscript's; README + UserGuide text.md.
FileKind must treat jpf/jpx/j2k/j2c as raster. No version bump. Do not push.
Tests: sniffing, decode (Assume converter present), missing-tool hint (package-private hook), timeout kills process (stub script).

## Current state
Java 17-ish / Maven multi-module (`app`, `lsp` submodule pinned v1.0.0), version 1.3.0, branch base local `1.3.0`.
`FileKind` has raster exts incl. heic/heif/avif/jp2; magic sniff has no ftyp/JP2. `ImageLoader.load(byte[])` throws
"not an image format that can be shown" when no ImageIO reader. `PreviewPanel.load` RASTER_IMAGE -> ImageLoader.
Ghostscript path comes via `Preferences.ghostscriptPath` -> `OcelotWindow` -> `PreviewPanel.show(..., gsPath)`;
`PreferencesDialog` has the field under "Preview".

## Design decisions
- Hook in `ImageLoader.load(byte[],..)`: if no ImageIO reader and `ExternalImageDecoder.sniff` recognises the bytes,
  decode externally. Keeps callers unchanged. Alternative (hook in PreviewPanel) rejected: would skip other callers.
- Converter path override: one Preferences field "imageConverterPath" (a converter executable; behaviour picked by its
  file name: sips/magick/convert/heif-convert/opj_decompress). Passed via a static setter (volatile) set in OcelotWindow
  before `previewPanel.show`, avoiding a signature change in PreviewPanel.show (alternative: extra parameter + test edits).
- Loaded.format shows "HEIC"/"AVIF"/"JPEG 2000" rather than "png".
- Output PNG must be read by ImageLoader; ImageLoader's own reader found PNG so no recursion.

## Tasks
- [x] Plan committed
- [x] ExternalImageDecoder (sniff, find, convert, timeout, hints)
- [x] ImageLoader hook; FileKind extensions + magic
- [x] Preferences + PreferencesDialog + OcelotWindow plumbing
- [x] Fixtures + tests
- [x] README, UserGuide
- [x] `mvn -q -o clean package` green; report count

## Verification
Unit tests; manual run of converters on generated fixtures (HEIC with rotation EXIF via heif-enc/magick; JP2 via opj_compress).

## Risks
sips AVIF support unknown; heif-convert rotation behaviour; ImageMagick without HEIC delegate; headless env PATH lacks Homebrew.

## Restart notes
Worktree: $KIROCREW_SCRATCH/oe-heic (/Users/rich/.kiro/crew/scratch/8c91e018/oe-heic), branch Feature_HEIC_JP2 off 1.3.0.
Setup: `git submodule update --init`; copy gitignored app/src/main/java/com/glowingcat/ocelotedit/License.java from main checkout.
Build: `mvn -q -o clean package`.

## Results
- Full `mvn -q -o clean package` green: 591 tests, 0 failures, 0 skipped (15 in ExternalImageDecoderTest).
- Findings: `sips` decodes HEIC, AVIF and JP2/J2K here but does NOT apply HEIF irot/imir (checked against an iPhone sample: 180 degrees off), so
  the decoder parses irot/imir of the primary item and rotates sips output itself. ImageMagick, heif-convert already apply it (no double rotation;
  verified, `-auto-orient` is a no-op after libheif). Homebrew ImageMagick here has no JP2 delegate: it fails and the next tool is tried.
- Unknown converter file names are called like ImageMagick. Converter path in Settings = one field ("Image converter").
- Untested: Windows, Linux, MacPorts paths, very large HEIC (grid tiles) via sips, animated/multi-image HEIC (heif-convert picks out*.png first).
