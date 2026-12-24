# AGENTS.md

`README.md` is the source of truth for features, setup, launch and CLI commands, scoring rules, audio-fixture conversion, and screenshot flags. This file only keeps facts that are not there (or that contradict it). Keep it that way: when you learn a non-obvious repo fact, add it here; if the README later covers an entry, delete it and leave the pointer.

## Build / verify

- Build/launch commands and the core install sequence: see README.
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
- TarsosDSP's `AudioDispatcherFactory.fromDefaultMicrophone(int,int)` is (bufferSize, overlap), NOT (sampleRate, bufferSize). The 3-arg overload is (sampleRate, bufferSize, overlap). Passing `(44100, 1024)` to the 2-arg version created 1-second audio events and YIN only saw the first 512 samples of each. `MicInput` calls the 3-arg version with (44100, 2048, 1024). YIN allocates only `bufferSize / 2` lags: with 1024 samples its minimum pitch is ~86 Hz, so the baritone's low written notes (A3-F4, sounding ~65–92 Hz) were missing or clamped to 86 Hz. Keep the 2048 buffer (min ~43 Hz); the hop is 1024 samples (~23 ms), which is why `SILENCE_FRAMES` is 3 (~70 ms).
- TarsosDSP's `WaveformWriter` writes the dispatcher's raw line bytes (big-endian on this Mac) under whatever header format you pass. Declaring little-endian makes every sample byte-swapped noise. `MicInput.RecordingProcessor` converts from the float buffer to 16-bit little-endian PCM itself and must not be replaced by WaveformWriter.
- The note-level cutoff is checked in `MicInput.acceptsPitch` against the per-event peak reported by `GainLevelProcessor` (new tail after gain) before the 50 ms `PitchDurationGate`. `TunerView` maps the cutoff line on the same −48..0 dBFS gauge scale, so keep threshold constants in `SessionSettings` and the gauge floor in sync. Below-cutoff frames are treated as unpitched (not just skipped) so they restart candidates and eventually fire `onSilence`.
- Java Sound exposes **no** gain control for the mic line on macOS (verified: zero controls on the default `TargetDataLine` TarsosDSP opens, LE or BE). The tuner Mic-volume slider therefore drives the macOS *system* input volume via `osascript` (`SystemInputVolume`: `get volume settings` / `set volume input volume N`), because hardware gain is set before the ADC and can actually prevent clipping. The value is deliberately left as set on quit (mirrors the Sound-settings slider). The `mic-gain` setting is only applied when `--mic-gain` is passed explicitly for that launch (`hasCliOverride` in `Main`) — values saved by the former in-app dB slider (e.g. -21 dB) otherwise double-attenuate with the system volume and starve YIN (verified live: a -24 dBFS tone locks every frame at 0/-6 dB trim, ~never at -12/-21). Relatedly, `GainLevelProcessor` must gain only the non-overlapped tail of each event: TarsosDSP slides the reused float buffer, so the overlapped head was already gained in the previous event.

## Sheet loading pipeline

The README describes the MuseScore cleanup (editorial notes, tempo mark) but not the mechanism: every load runs `SheetMusicView.load()` → `MusicXmlPreprocessor.prepare()` → `ScoreFile.load()` → `sheetView.setScore()`, using a temp `.xml` (DOCTYPE stripped, `deleteOnExit`) with passes in this order: title override, part-name removal, editorial-word removal, metronome insertion. Put new score-wide XML fixes here, not in the view.

- Also not in the README: Sheetmusic4J engraves `<part-name>` at every system start; source files set `print-object="no"` but 0.0.5 ignores it, so the preprocessor clears the text. That is the "instrument name on every bar" issue.
- `.mxl` input is read from the `score.xml` zip entry, falling back to the first `.xml` entry.

## Fixture gotcha

The README covers `.mxl`/`.mp3` fixture pairs, required MP3 encoding, `PieceCase`, and MP3→WAV decoding. It does not mention that `MusicPieceScoringIntegrationTest.allMxlPieces()` auto-discovers every `.mxl` in `core/src/test/resources`, so dropping in a bare `.mxl` also adds a test case.

## Prima Vista (sight-reading)

- `PrimaVistaGenerator` owns the Easy rules and the only round-length constant (`MEASURE_COUNT = 16`); Prima Vista is a main-menu screen (`PrimaVistaMenuView`, `Screen.PRIMA_VISTA`), not an exercise family in `ExerciseCatalog`. `PrimaVistaRange` stores written MIDI bounds in `SessionSettings` (`prima-vista-low`/`prima-vista-high`) and clamps them to the selected instrument's written range (Concert Pitch falls back to C2–C6). Range selectors allow any span down to `MIN_SPAN_SEMITONES = 1` (a single step between lowest and highest, no wrap-around); moving one bound pushes the other when needed. Very narrow ranges with fewer than two naturals fall back to the chromatic notes inside the selected range, while normal bands expand (possibly overlapping) to keep at least two naturals.
- Each run is generated with a fresh `Random`; selection, replay via the Play button, launch and instrument changes all call `prepareFreshPrimaVistaExercise()`. Selecting a tile or starting a saved Prima Vista session forces mode `FIRST_NOTE` and difficulty `EASY` (timing ignored). While a Prima Vista score is loaded, the practice back button/Esc return to `Screen.PRIMA_VISTA` rather than the exercise library.
- The scorer still receives the full 16-bar score (64 notes, Easy cap 320). The engraver also receives all 16 fixed measures at once; `SheetMusicView.setRevealQuarters()` drives Sheetmusic4J's `revealTime` so only the revealed prefix (initial 2 measures, then +1 per completed measure, always one look-ahead) is painted. The layout never changes and previous measures/feedback stay in place.
- The range selectors and tiles live in `PrimaVistaMenuView`; it regenerates deterministic preview exercises for the tiles. Progress is recorded as completed measures/16, not notes/64.
