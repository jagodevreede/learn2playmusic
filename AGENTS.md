# AGENTS.md

`README.md` is the source of truth for features, setup, launch and CLI commands, scoring rules, audio-fixture conversion, and screenshot flags. This file only keeps facts that are not there (or that contradict it). Keep it that way: when you learn a non-obvious repo fact, add it here; if the README later covers an entry, delete it and leave the pointer.

## Build / verify

- Build/launch commands: see README. Use its `mvn -q install` step — `mvn ... -pl desktop` alone can't resolve `core` on a fresh clone.
- Test all: `mvn -q test`
- Single test: `mvn -q -pl core -Dtest=MusicXmlParserTest test`. For a desktop test use `mvn -q -pl desktop -am -Dtest=CliOptionsTest -Dsurefire.failIfNoSpecifiedTests=false test` — without that last flag, `-am` fails because `core` has no test matching the filter.
- No CI workflows, formatter/lint/typecheck config, or Maven wrapper here. Don't invent those commands.

## Toolchain quirks

- TarsosDSP 2.5 comes from the non-central repo `https://mvn.0110.be/releases` declared in both POMs — first resolve needs network.
- Sheet rendering is Sheetmusic4J 0.0.5: `core` artifact for the model, `fxviewer` for the JavaFX canvas.
- Unit tests don't start a JavaFX toolkit: constructing `SheetMusicView` throws `Toolkit not initialized`. Fake the `PlaybackSheetView` interface instead (see `ScheduledPlaybackTest`).
- `SheetMusicView` manually mirrors the ScrollPane position into `SheetView.setViewportTop` / `setViewportHeight` because SheetView paints only a sliding canvas window (~8000px max). Preserve this when touching scroll/zoom/follow logic.

## Sheet loading pipeline

The README describes the MuseScore cleanup (editorial notes, tempo mark) but not the mechanism: every load runs `SheetMusicView.load()` → `MusicXmlPreprocessor.prepare()` → `ScoreFile.load()` → `sheetView.setScore()`, using a temp `.xml` (DOCTYPE stripped, `deleteOnExit`) with passes in this order: title override, part-name removal, editorial-word removal, metronome insertion. Put new score-wide XML fixes here, not in the view.

- Also not in the README: Sheetmusic4J engraves `<part-name>` at every system start; source files set `print-object="no"` but 0.0.5 ignores it, so the preprocessor clears the text. That is the "instrument name on every bar" issue.
- `.mxl` input is read from the `score.xml` zip entry, falling back to the first `.xml` entry.

## Fixture gotcha

The README covers `.mxl`/`.mp3` fixture pairs, required MP3 encoding, `PieceCase`, and MP3→WAV decoding. It does not mention that `MusicPieceScoringIntegrationTest.allMxlPieces()` auto-discovers every `.mxl` in `core/src/test/resources`, so dropping in a bare `.mxl` also adds a test case.
