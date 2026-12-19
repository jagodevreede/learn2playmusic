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
- `SheetView.noteHighlights()` only colors existing score `MusicElement`s. Wrong-note feedback therefore highlights the expected note gray and draws the detected pitch as a red notehead in an overlay `Pane` stacked above `SheetView` in a `StackPane` (see `SheetMusicView.showDetectedNote`), positioned in layout coords × zoom using Sheetmusic4J's `ScorePainter.paintNotehead`; accidentals are engraved at 4× the staff gap.
- jump3r writes the first MP3 frame of a take with channel-mode-extension bits `0b10` despite mono (`ff fb 90 e4…` instead of `…c4`). ffmpeg/mpg123 ignore that, but Audacity 2.4's importer rejects the frame, rescans to the next frame at offset 417 and refuses the file. `Mp3Converter.AudacityCompatibleMp3Stream` clears those bits on the first frame only — don't remove it; the same one-byte patch (`& 0xCF` on byte 3) fixes already-recorded takes.
- TarsosDSP's `AudioDispatcherFactory.fromDefaultMicrophone(int,int)` is (bufferSize, overlap), NOT (sampleRate, bufferSize). The 3-arg overload is (sampleRate, bufferSize, overlap). Passing `(44100, 1024)` to the 2-arg version created 1-second audio events and YIN only saw the first 512 samples of each. `MicInput` now calls the 3-arg version with (44100, 1024, 512).
- TarsosDSP's `WaveformWriter` writes the dispatcher's raw line bytes (big-endian on this Mac) under whatever header format you pass. Declaring little-endian makes every sample byte-swapped noise. `MicInput.RecordingProcessor` converts from the float buffer to 16-bit little-endian PCM itself and must not be replaced by WaveformWriter.
- Java Sound exposes **no** gain control for the mic line on macOS (verified: zero controls on the default `TargetDataLine` TarsosDSP opens, LE or BE). The tuner Mic-volume slider therefore drives the macOS *system* input volume via `osascript` (`SystemInputVolume`: `get volume settings` / `set volume input volume N`), because hardware gain is set before the ADC and can actually prevent clipping. The value is deliberately left as set on quit (mirrors the Sound-settings slider). The `mic-gain` setting is only applied when `--mic-gain` is passed explicitly for that launch (`hasCliOverride` in `Main`) — values saved by the former in-app dB slider (e.g. -21 dB) otherwise double-attenuate with the system volume and starve YIN (verified live: a -24 dBFS tone locks every frame at 0/-6 dB trim, ~never at -12/-21). Relatedly, `GainLevelProcessor` must gain only the non-overlapped tail of each event: TarsosDSP slides the reused float buffer, so the overlapped head was already gained in the previous event.

## Sheet loading pipeline

The README describes the MuseScore cleanup (editorial notes, tempo mark) but not the mechanism: every load runs `SheetMusicView.load()` → `MusicXmlPreprocessor.prepare()` → `ScoreFile.load()` → `sheetView.setScore()`, using a temp `.xml` (DOCTYPE stripped, `deleteOnExit`) with passes in this order: title override, part-name removal, editorial-word removal, metronome insertion. Put new score-wide XML fixes here, not in the view.

- Also not in the README: Sheetmusic4J engraves `<part-name>` at every system start; source files set `print-object="no"` but 0.0.5 ignores it, so the preprocessor clears the text. That is the "instrument name on every bar" issue.
- `.mxl` input is read from the `score.xml` zip entry, falling back to the first `.xml` entry.

## Fixture gotcha

The README covers `.mxl`/`.mp3` fixture pairs, required MP3 encoding, `PieceCase`, and MP3→WAV decoding. It does not mention that `MusicPieceScoringIntegrationTest.allMxlPieces()` auto-discovers every `.mxl` in `core/src/test/resources`, so dropping in a bare `.mxl` also adds a test case.
