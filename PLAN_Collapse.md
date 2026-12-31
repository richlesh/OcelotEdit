# PLAN_Collapse: code folding (collapse / expand) in OcelotEdit

## Goal and requirements (as given)
Add collapse/expand (code folding) in the editor for hierarchical data files like HTML, XML, JSON and programming languages:
- small triangles in the gutter that open/close blocks of lines, with a collapsed marker line (e.g. `{ ... }`)
- keyboard shortcuts and menu items: Collapse/Expand, Collapse All, Expand All, Collapse to level N
- fold state remembered per tab while open
- folding stays correct while editing (ranges recomputed incrementally/debounced)
- search / go-to-line auto-expand hidden lines
- fold-range detection per language: brace/bracket matching for C-family/JSON/JS/Java (ignoring strings and comments); tag matching for HTML/XML (void tags, self-closing, comments, script/style); indentation-based for Python/YAML/Markdown headings
- fold-range finders are pure classes with unit tests
- no version bump
- another worker adds LSP on branch `1.3.0`: keep editor-pane changes localized (new classes, minimal hooks)

## Current state of the repo (found)
- Java 21 (JDK 25 installed), Maven multi-module (`pom.xml`, `app/`), version 1.1.0, Swing + FlatLaf + RSyntaxTextArea (RSTA) 3.5.3, JUnit 4 tests under `app/src/test/java/com/glowingcat/ocelotedit`.
- `TextDocument` owns one `RSyntaxTextArea` + `RTextScrollPane` per open file (so fold state is naturally per tab). It already calls `setCodeFoldingEnabled(true)` and `setFoldIndicatorEnabled(true)`, so RSTA's stock fold parsers and gutter already work, but: no menus/shortcuts, no collapsed marker, stock parsers are coarse (e.g. no Markdown, Python/YAML are RSTA's own), no collapse-to-level, no auto-expand on search/goto (RSTA only draws a line under a collapsed line).
- Menus are built in `OcelotWindow.buildMenuBar` (Edit, Search, Plugins, View, Window, Help). Docs: README.md "Features", `UserGuide.textbundle/text.md`.

## Design decisions
- Reuse RSTA's fold infrastructure (FoldManager keeps collapsed state across reparses, debounced reparse on edit, gutter indicators, hidden-line layout). Do not write a new gutter or view.
- New package-private pure classes in `com.glowingcat.ocelotedit.folding`: `FoldRange(startLine, endLine)`, `FoldFinder` interface (`List<FoldRange> find(String text)`), `BraceFoldFinder` (skips strings, line/block comments, char literals; `{}` and `[]`; option for `#` comments / backtick strings), `TagFoldFinder` (HTML/XML), `IndentFoldFinder` (Python/YAML, tab width aware), `MarkdownFoldFinder` (headings, fenced code), `FoldFinders.forSyntax(style)`.
- `FoldParserAdapter implements FoldParser`: runs a finder on the text and builds RSTA `Fold` trees (registered in `FoldParserManager` per syntax; this is global but only for syntaxes we handle, others keep RSTA's parser).
- `FoldingTextArea extends RSyntaxTextArea`: paints `{ ... }` style marker chip on collapsed lines, reveals hidden lines when the caret lands in them (covers Find, Replace, Go to Line, undo, check-JSON error jump), and exposes collapse/expand/collapseAll/expandAll/collapseToLevel/toggle at caret. Chosen over wrapping caret listeners elsewhere: one class, hook is a one-line change (`new RSyntaxTextArea` -> `new FoldingTextArea`) in `TextDocument`.
- `FoldMenu`: builds the "Fold" menu; one-line hook in `OcelotWindow.buildMenuBar`.
- Triangle gutter icons: `TriangleFoldIcon extends FoldIndicatorIcon`.
- Alternatives rejected: own folding model with hidden-line view (large, fragile); using RSTA stock parsers only (does not meet per-language requirements, not unit-testable without a text area).
- Shortcuts: Collapse = Cmd/Ctrl+Alt+[ , Expand = Cmd/Ctrl+Alt+] , Collapse All = Cmd/Ctrl+Shift+- , Expand All = Cmd/Ctrl+Shift+= (checked: none in use).

## Tasks
- [x] PLAN committed first
- [x] FoldRange, FoldFinder, BraceFoldFinder + tests
- [x] TagFoldFinder + tests
- [x] IndentFoldFinder, MarkdownFoldFinder + tests
- [x] FoldFinders registry (syntax -> finder) + adapter to RSTA Folds
- [x] FoldingTextArea (marker, reveal, commands) + triangle icons, hook in TextDocument
- [x] FoldMenu + hook in OcelotWindow
- [x] Headless Swing tests (fold, collapse levels, reveal on goto/find, state survives edit)
- [x] README + UserGuide
- [x] Full `mvn test`, copy PLAN back, remove worktree

## Verification
Unit tests for each finder (nesting, strings/comments, void tags, script/style, indentation, headings). Swing tests that create a `TextDocument`, drive folding and assert hidden lines. Full `mvn -q test`. GUI look (marker, triangles) is not screenshot-verified unless noted below.

## Risks
- RSTA's fold repaint/hidden-line layout with word wrap on (WrappedSyntaxView) and marker painting position.
- Merge with 1.3.0 (LSP) touching `TextDocument` constructor and menu bar: hooks kept to a few lines.
- Registering parsers in a global singleton affects all text areas (intended).
- Large files: finders are O(n) per reparse; RSTA debounces parse (default 1250 ms).

## Restart notes
- Worktree: `$KIROCREW_SCRATCH/oe-collapse` (/Users/rich/.kiro/crew/scratch/8c91e018/oe-collapse), branch `Feature_Collapse` off `main` (53cffa3).
- Build/test: `mvn -q -DskipTests package` / `mvn test` from the worktree root (headless tests skip when no display).
- Main checkout only gets this PLAN file (untracked).

## Outcome
- Done and tested: finders (unit tests), RSTA adapter, marker, triangles (always shown), Fold menu, reveal on goto/find/caret, per-file state, docs. Full `mvn test`: 573 tests pass.
- Not done / limits: HTML `<script>` bodies are not brace-folded; two blocks starting on one line (`[{`) fold only the outer; Python triple-quoted/YAML block scalars treated as code; no Windows/Linux check; shortcuts not tried by hand; license salt file `License.java` (gitignored) copied into the worktree only to build.
