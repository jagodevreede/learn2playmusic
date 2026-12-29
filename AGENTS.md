# AGENTS.md

This file is for developers and agents. `README.md` is the user-facing source of truth for features, setup, launch, CLI commands, app usage and scoring rules. This file keeps developer/technical facts: build verification, architecture, implementation details, offline audio-file scoring and fixtures, screenshot flags, artwork generation, and status/roadmap. When a technical fact becomes user-facing in the README, delete it here and leave the pointer; when you learn a non-obvious repo fact, add it here.

## Build / verify

- Build/launch commands and the core install sequence: see README.
- Test all: `mvn -q test`
- Single test: `mvn -q -pl core -Dtest=MusicXmlParserTest test`. For a desktop test use `mvn -q -pl desktop -am -Dtest=CliOptionsTest -Dsurefire.failIfNoSpecifiedTests=false test` — without that last flag, `-am` fails because `core` has no test matching the filter.
- CI workflows live in `.github/workflows/` (`latest.yml`, `release.yml`); no formatter/lint/typecheck config or Maven wrapper here. Don't invent those commands.
- Desktop packaging: `./scripts/package-desktop.sh` (macOS/Linux) and `./scripts/package-windows.ps1` (Windows) build self-contained packages with JDK `jpackage` under `target/package/`. They build for the host OS and architecture only.

## Commit conventions

- Use Conventional Commits: `<type>(<optional scope>): <summary>` (for example `feat(audio): add configurable note-start pitch gate`). Start the summary lowercase, use imperative mood, and keep it under ~72 characters with no trailing period. Keep an explanatory body when useful.
- Types: `feat`, `fix`, `docs`, `test`, `refactor`, `chore`, `build`, `ci`. Common scopes: `core`, `desktop`, `audio`, `scoring`. Mark breaking changes with `!` after the type/scope or a `BREAKING CHANGE:` footer.
- The entire history uses this format; new commits should too.

## Desktop packaging (jpackage)

- `scripts/package-desktop.sh` handles macOS and Linux x86_64/ARM64; `scripts/package-windows.ps1` mirrors it for Windows x86_64. Both run Maven `package` + `dependency:copy-dependencies`, create `target/package/input`, separate modular JavaFX jars from the placeholder jars, run `jpackage --type app-image`, then build the final artifact: DMG from the `.app` on macOS, `.tar.gz` of the app image on Linux, or `.zip` of the app image on Windows.
- Artifact names are `Learn2PlayMusic-<platform>-<ARTIFACT_VERSION>.<ext>`: `osx-x86_64`/`osx-aarch64` `.dmg`, `linux-x86_64`/`linux-aarch64` `.tar.gz`, `windows-x86_64` `.zip`. The Linux app images launch via `Learn2PlayMusic/bin/Learn2PlayMusic`; the Windows one via `Learn2PlayMusic\Learn2PlayMusic.exe`.
- JavaFX must be linked into the runtime image via `jpackage --module-path <javafx jars> --add-modules javafx.controls,javafx.swing,...` (jlink pulls in the rest). Do not put JavaFX on the application classpath: launching an `Application` subclass then fails with "JavaFX runtime components are missing" (and a classpath workaround logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'"). Our Maven dependency resolution includes an empty classifier-less jar alongside each platform jar; select the JavaFX jars that actually contain `module-info.class`.
- The project uses JavaFX **25.0.5.1 LTS** (version and dependency/plugin management live in the root `pom.xml`); the POM compiler release is 25, so both build and runtime require JDK 25. CI uses Zulu 25. JavaFX 25.0.5.1 publishes `linux`, `linux-aarch64`, `win`, `mac` and `mac-aarch64` classifiers. Linux aarch64 is provided but not officially supported by Gluon; there is no Windows arm64 classifier in any JavaFX release. JavaFX 27 requires JDK 25 and drops official macOS x86_64 support (per Oracle/OpenJFX release notes), so 25 LTS keeps Intel Mac coverage.
- With JavaFX modules linked, `Main` works directly as `jpackage --main-class`; no separate non-Application launcher is needed. `--java-options --enable-native-access=ALL-UNNAMED,javafx.graphics` avoids the Java 25 restricted-method warning from JavaFX's native loader.
- macOS rejects `--app-version` values whose first component is 0 and only accepts 1-3 numeric components. The root POM declares `1.0.0-SNAPSHOT` and is the parent of both modules, which inherit the version; the scripts default `APP_VERSION=1.0.0` for the numeric bundle version and `ARTIFACT_VERSION=$APP_VERSION` for the artifact filename. Latest snapshot builds pass `APP_VERSION=1.0.0` and `ARTIFACT_VERSION=1.0.0-SNAPSHOT` so artifacts keep the snapshot suffix while the bundle version stays valid.
- `packaging/macos/Info.plist` overrides jpackage's `Info-lite.plist.template` (keep the `DEPLOY_*` placeholders so jpackage substitutes bundle ID/name/version/icon). It provides a custom `NSMicrophoneUsageDescription`; `--mac-app-category education` sets `public.app-category.education`.
- Verified on Intel macOS (x86_64, JDK 25, JavaFX 25.0.5.1): `mvn -q test` passes; script produced `Learn2PlayMusic.app` and `Learn2PlayMusic-osx-x86_64-1.0.0-SNAPSHOT.dmg`; the packaged launcher initializes JavaFX and captures the startup/exercise snapshots. Linux x86_64 packaging verified in Docker (`maven:3.9-eclipse-temurin-25`), producing `Learn2PlayMusic-linux-x86_64-1.0.0-SNAPSHOT.tar.gz` with the JavaFX 25.0.5.1 linux classifiers. The Windows PowerShell script passes PowerShell syntax parsing; the full five-platform CI matrix is verified through GitHub Actions.

## Release automation (JReleaser)

- `jreleaser.yml` uses JReleaser **1.27.0** syntax (`project.languages.java`, `project.license` required by validation, explicit `release.github` owner/repo, tag `v{{projectVersion}}`, release name `Learn2Play Music {{projectVersion}}`, `project.snapshot.label: latest`). The single `NATIVE_PACKAGE` distribution `learn2playmusic` lists five artifacts under `artifactsDir: target/package`: `Learn2PlayMusic-osx-x86_64-{{projectVersion}}.dmg` (`osx-x86_64`), `Learn2PlayMusic-osx-aarch64-{{projectVersion}}.dmg` (`osx-aarch_64`), `Learn2PlayMusic-linux-x86_64-{{projectVersion}}.tar.gz` (`linux-x86_64`), `Learn2PlayMusic-linux-aarch64-{{projectVersion}}.tar.gz` (`linux-aarch_64`), and `Learn2PlayMusic-windows-x86_64-{{projectVersion}}.zip` (`windows-x86_64`). Artifact filenames use `aarch64`; JReleaser's platform ids use `osx-aarch_64`/`linux-aarch_64`.
- `project.version` is intentionally absent from `jreleaser.yml`; it comes from `JRELEASER_PROJECT_VERSION` (set by the workflows). Local dry-run: build with `APP_VERSION=1.0.0 [ARTIFACT_VERSION=1.0.0-SNAPSHOT] ./scripts/package-desktop.sh`, provide the other platforms' files (or dummy files) with the matching platform/version names, then `JRELEASER_PROJECT_VERSION=... JRELEASER_GITHUB_TOKEN=dummy jreleaser full-release --dry-run --settings-file /tmp/empty.properties` (the dummy token avoids using the real token in `~/.jreleaser/config.properties`). `out/` is gitignored.
- `.github/workflows/latest.yml` mirrors sdkman-ui's early-access pipeline across a matrix: `precheck` on `ubuntu-latest` reads the root POM version with `mvn -q -N help:evaluate`, requires `x.y.z-SNAPSHOT` with first number >= 1, and outputs `PROJECT_VERSION`/`APP_VERSION`; `build` runs on `macos-15-intel` (`osx-x86_64`), `macos-15` (arm64, `osx-aarch64`), `ubuntu-latest` (`linux-x86_64`), `ubuntu-24.04-arm` (`linux-aarch64`) and `windows-latest` (`windows-x86_64`), sets up Zulu 25, runs `scripts/package-desktop.sh` or `scripts/package-windows.ps1` with `APP_VERSION=x.y.z` and `ARTIFACT_VERSION=x.y.z-SNAPSHOT`, and uploads `package-<platform>` artifacts; `publish` on `ubuntu-latest` downloads `package-*` merged into `target/package` and runs `jreleaser/release-action@v2` pinned to `1.27.0` with `JRELEASER_PROJECT_VERSION=x.y.z-SNAPSHOT` and job-level `contents: write`. JReleaser overrides the configured `tagName` with `project.snapshot.label` for snapshots, so it creates/updates the prerelease tagged `latest` with all five artifacts + `checksums_sha256.txt` via `overwrite: true`. Concurrency group `latest-build` cancels older runs; never add a tag-push trigger (JReleaser tags would loop); only the root POM declares the project version.
- `.github/workflows/release.yml` is manual `workflow_dispatch` only (no tag trigger, since JReleaser creates the `v<version>` tag itself). A `precheck` job validates the version (`^[1-9][0-9]*\.[0-9]+\.[0-9]+$`, matching jpackage's CFBundleVersion restriction and JReleaser's semver pattern); the same five-platform `build` matrix runs packaging with `APP_VERSION=<version>` and uploads `package-<platform>`; the `publish` job on `ubuntu-latest` downloads them and runs `jreleaser/release-action@v2` with `version: '1.27.0'`, `JRELEASER_PROJECT_VERSION`, `JRELEASER_GITHUB_TOKEN: secrets.GITHUB_TOKEN`, and `permissions: contents: write`. `publish` checkout uses `fetch-depth: 0` for the changelog; JReleaser logs upload from `out/jreleaser/`.
- `jreleaser-schema-1.27.0.json` is generated by `jreleaser json-schema` in the repo root; don't commit it. `project.license` is currently set to `Apache-2.0` (matching sdkman-ui) to satisfy JReleaser validation; the repo has no LICENSE file yet.
- Local JReleaser CLI 1.27.0 is installed via SDKMAN; config validation and `--dry-run` with all five snapshot artifacts succeeded (checksums and release asset list for `latest`).

## Architecture

- **core module**: Pure Java library for parsing and scoring
- **desktop module**: JavaFX UI with sheet music rendering and audio input. Besides `Main` at `com.learn2playmusic.desktop`, classes are grouped into functional packages: `audio` (mic, metronome, recording, MP3), `sheet` (rendering and MusicXML prep), `playback` (clock and scheduled stepping), `performance` (scoring listener, report, export, Prima Vista bonus), `settings` (persisted/CLI settings and instruments), `exercise` (exercise file store), `ui` (views, dialogs, widgets and label choices), and `util` (formatting helpers). Tests mirror these packages.
- **TarsosDSP**: Used for low-latency microphone capture, pitch detection and temporary WAV staging of scored runs
- **jump3r**: Pure-Java LAME port that encodes a completed run's staged WAV when MP3 is exported (no external ffmpeg needed)

## Toolchain quirks

- TarsosDSP 2.5 comes from the non-central repo `https://mvn.0110.be/releases` declared in the root POM and inherited by both modules — first resolve needs network.
- Sheet rendering is Sheetmusic4J 0.0.5: `core` artifact for the model, `fxviewer` for the JavaFX canvas.
- Unit tests don't start a JavaFX toolkit: constructing `SheetMusicView` throws `Toolkit not initialized`. Fake the `PlaybackSheetView` interface instead (see `ScheduledPlaybackTest`).
- `SheetMusicView` manually mirrors the ScrollPane position into `SheetView.setViewportTop` / `setViewportHeight` because SheetView paints only a sliding canvas window (~8000px max). Preserve this when touching scroll/zoom/follow logic.
- `SheetView.noteHighlights()` only colors existing score `MusicElement`s. Wrong-note feedback therefore highlights the expected note gray and draws the detected pitch as a red notehead in an overlay `Pane` stacked above `SheetView` in a `StackPane` (see `SheetMusicView.showDetectedNote`), positioned in layout coords × zoom using Sheetmusic4J's `ScorePainter.paintNotehead`; accidentals are engraved at 4× the staff gap.
- jump3r writes the first MP3 frame of an export with channel-mode-extension bits `0b10` despite mono (`ff fb 90 e4…` instead of `…c4`). ffmpeg/mpg123 ignore that, but Audacity 2.4's importer rejects the frame, rescans to the next frame at offset 417 and refuses the file. `Mp3Converter.AudacityCompatibleMp3Stream` clears those bits on the first frame only — don't remove it; the same one-byte patch (`& 0xCF` on byte 3) fixes already-exported files.
- TarsosDSP's `AudioDispatcherFactory.fromDefaultMicrophone(int,int)` is (bufferSize, overlap), NOT (sampleRate, bufferSize). The 3-arg overload is (sampleRate, bufferSize, overlap). Passing `(44100, 1024)` to the 2-arg version created 1-second audio events and YIN only saw the first 512 samples of each. `MicInput` calls the 3-arg version with (44100, 2048, 1024). YIN allocates only `bufferSize / 2` lags: with 1024 samples its minimum pitch is ~86 Hz, so the baritone's low written notes (A3-F4, sounding ~65–92 Hz) were missing or clamped to 86 Hz. Keep the 2048 buffer (min ~43 Hz); the hop is 1024 samples (~23 ms), which is why `SILENCE_FRAMES` is 3 (~70 ms).
- TarsosDSP's `WaveformWriter` writes the dispatcher's raw line bytes (big-endian on this Mac) under whatever header format you pass. Declaring little-endian makes every sample byte-swapped noise. `MicInput.RecordingProcessor` converts from the float buffer to 16-bit little-endian PCM itself and must not be replaced by WaveformWriter.
- The note-level cutoff is checked in `MicInput.acceptsPitch` against the per-event peak reported by `GainLevelProcessor` (new tail after gain) before the configurable `PitchDurationGate` (`note-start-ms`, 20–250 ms, default 50 ms; `NoteStartControl` marks 120 BPM note values and is shared by `TunerView` and `SettingsMenuView`). `TunerView` maps the cutoff line on the same −48..0 dBFS gauge scale, so keep threshold constants in `SessionSettings` and the gauge floor in sync. Below-cutoff frames are treated as unpitched (not just skipped) so they restart candidates and eventually fire `onSilence`.
- Java Sound exposes **no** gain control for the mic line on macOS (verified: zero controls on the default `TargetDataLine` TarsosDSP opens, LE or BE). The tuner Mic-volume slider therefore drives the macOS *system* input volume via `osascript` (`SystemInputVolume`: `get volume settings` / `set volume input volume N`), because hardware gain is set before the ADC and can actually prevent clipping. The value is deliberately left as set on quit (mirrors the Sound-settings slider). The `mic-gain` setting is only applied when `--mic-gain` is passed explicitly for that launch (`hasCliOverride` in `Main`) — values saved by the former in-app dB slider (e.g. -21 dB) otherwise double-attenuate with the system volume and starve YIN (verified live: a -24 dBFS tone locks every frame at 0/-6 dB trim, ~never at -12/-21). Relatedly, `GainLevelProcessor` must gain only the non-overlapped tail of each event: TarsosDSP slides the reused float buffer, so the overlapped head was already gained in the previous event.

## Sheet loading pipeline

The README gives the user-facing MuseScore note (editorial notes removed, visible tempo mark added). The mechanism: every load runs `SheetMusicView.load()` → `MusicXmlPreprocessor.prepare()` → `ScoreFile.load()` → `sheetView.setScore()`, using a temp `.xml` (DOCTYPE stripped, `deleteOnExit`) with passes in this order: title override, part-name removal, editorial-word removal, metronome insertion. Put new score-wide XML fixes here, not in the view.

- MuseScore cleanup details: long editorial `slurring may be omitted...` notes that overlap the staff are removed, and when the file only has playback tempo (`<sound tempo=...>`) a visible `♩ = N` mark is engraved (merged with an `Allegro`-style tempo word in the first measure when present).
- Sheetmusic4J engraves `<part-name>` at every system start; source files set `print-object="no"` but 0.0.5 ignores it, so the preprocessor clears the text. That is the "instrument name on every bar" issue.
- `.mxl` input is read from the `score.xml` zip entry, falling back to the first `.xml` entry.

## Audio-file scoring (unit test / offline)

`FilePitchDetector` runs YIN pitch detection over a WAV file, aligns detections to the score's expected note start times (nearest-in-time detection matching expected MIDI), and scores via `ScoringEngine`. It handles transposing instruments (e.g., baritone sax = down 21 semitones) automatically from the MusicXML `<transpose>` element. The included fixture (`the b on sax.mxl` + `the b on sax.mp3`, a recording of 16 notes) reaches its length-aware cap on Easy/Medium; its live timing does not satisfy Hard's ±30 ms window. Audio fixtures are stored as MP3 to avoid large binaries in git: use **MPEG-1 Layer III, 44.1 kHz, mono, 64 kbps CBR**, so the existing `mp3spi` test dependency can decode them. The Flight of the Bumblebee fixture was converted from stereo/24 kHz with its ~100 ms lead-in trimmed, so its notes line up with the score at the default ±150 ms onset window. The test decodes fixture MP3s to 16-bit PCM WAV files in a temp directory first (it also down-mixes stereo to mono, should you add such a fixture). `MusicPieceScoringIntegrationTest` is parameterized over the `.mxl` + `.mp3` fixture pairs in `pieces()` — same assertions, different input and different expected results ("the b on sax" reaches 80/80; the Bumblebee take reaches 500/500; "Pomp and Circumstance" (a direct score export) reaches 225/225, with rest slots currently assumed silent). A wrong-note case is checked for each pair, and a separate parameterized test prints the max scores (per difficulty) of every `.mxl` in `core/src/test/resources`; add a `PieceCase` entry when dropping in a new pair.

- `MusicPieceScoringIntegrationTest.allMxlPieces()` auto-discovers every `.mxl` in `core/src/test/resources`, so dropping in a bare `.mxl` also adds a test case.

To convert a recording into a compatible fixture (mono, 44.1 kHz, MP3 64 kbps CBR):

```bash
ffmpeg -i input.wav \
  -vn -map_metadata -1 \
  -ac 1 -ar 44100 \
  -c:a libmp3lame -b:a 64k \
  output.mp3
```

If the recording has a lead-in before the first note, trim it so the notes line up with the score's ticks (adjust `0.1` as needed; trim too much and the first note is lost — drop `-af` entirely when there is no lead-in):

```bash
ffmpeg -i input.mp3 \
  -vn -map_metadata -1 \
  -af "atrim=start=0.1,asetpts=PTS-STARTPTS" \
  -ac 1 -ar 44100 \
  -c:a libmp3lame -b:a 64k \
  output.mp3
```

Check the result with `ffprobe -v error -show_entries stream=codec_name,sample_rate,channels,bit_rate -of default=noprint_wrappers=1 output.mp3` — expect `mp3`, `44100`, `1`, `~64000`.

## Prima Vista (sight-reading)

- `PrimaVistaGenerator` owns the Easy rules, the only round-length constant (`MEASURE_COUNT = 16`), and these generation rules: no key signature, 4/4 quarter notes at 72 BPM; intervals start adaptively from the register's width (up to a 3rd–4th) and grow by one diatonic step per measure to an octave ceiling; F♯, C♯, B♭ and E♭ unlock at measures 9, 11, 13 and 15 respectively, never mixing sharps and flats within a measure; each pitch appears at most twice per measure and consecutive notes never repeat the same staff position. Prima Vista is a main-menu screen (`PrimaVistaMenuView`, `Screen.PRIMA_VISTA`), not an exercise family in `ExerciseCatalog`. `PrimaVistaRange` stores written MIDI bounds in `SessionSettings` (`prima-vista-low`/`prima-vista-high`) and clamps them to the selected instrument's written range (Concert Pitch falls back to C2–C6). Range selectors allow any span down to `MIN_SPAN_SEMITONES = 1` (a single step between lowest and highest, no wrap-around); moving one bound pushes the other when needed. Very narrow ranges with fewer than two naturals fall back to the chromatic notes inside the selected range, while normal bands expand (possibly overlapping) to keep at least two naturals.
- Each run is generated with a fresh `Random`; selection, replay via the Play button, launch and instrument changes all call `prepareFreshPrimaVistaExercise()`. Selecting a tile or starting a saved Prima Vista session forces mode `FIRST_NOTE` and difficulty `EASY` (timing ignored). While a Prima Vista score is loaded, the practice back button/Esc return to `Screen.PRIMA_VISTA` rather than the exercise library.
- The scorer still receives the full 16-bar score (64 notes, Easy cap 320). The engraver also receives all 16 fixed measures at once; `SheetMusicView.setRevealQuarters()` drives Sheetmusic4J's `revealTime` so only the revealed prefix (initial 2 measures, then +1 per completed measure, always one look-ahead) is painted. The layout never changes and previous measures/feedback stay in place.
- The range selectors and tiles live in `PrimaVistaMenuView`; it regenerates deterministic preview exercises for the tiles. `PrimaVistaTimeBonus` owns the time-bonus math: 16 bars × 4 beats at 72 BPM gives `IDEAL_DURATION_MS = 53333.33…`; bonus is 100 through ideal and drains linearly to 0 at 2× ideal, rounded to whole points, using elapsed first-onset→final-release time (pauses and held notes count). `PerformanceReport.withTimeBonus()` keeps note score/max separate while `score()/maxScore()` return the 420-point total; progress is recorded only when a round completes (manual stops/cancels do not set a best). `Main` drives the live HUD `ProgressBar` with an `AnimationTimer` reading `PitchProcessorListener.getElapsedPlayedMs(System.nanoTime())`; freeze it from the final report rather than the timer on completion. `SessionSettings` writes `progress-version=3`; loading any older version clears only `prima-vista/*` progress entries once (non-PV exercise progress remains note-based).
- Completion stalls until the final note's release (or a following accepted onset) so the report has its held duration. `MicInput` tracks the last qualified pitched frame and calls `PitchListener.onPitchReleased(timestampNs)` before `onSilence()`; `PitchProcessorListener` closes the active note there and only then fires `onPerformanceComplete()`. `onSilence()` must stay an idempotent fallback for direct tests. The summary's durations are detector-observed (onset to release/next onset), not sample-accurate physical note lengths, and Easy timing is measured but marked unjudged.
- Scored runs stage audio privately through `TakeRecorder` (temp WAV, no UI/settings/CLI record option). Completion transfers ownership of `TakeRecorder.Take` to the summary; `PerformanceSummaryView` triggers `PerformanceExporter.exportAsync`. Closing the summary deletes the temp WAV once any in-flight export finishes; cancelled/manual-stop runs delete it immediately. Prima Vista snapshots `loadedPrimaVistaXml` when generating the round so Export preserves that exact MusicXML even after later replays regenerate the cached exercise file.

## UI details and navigation

- Overall look: warm game-style "practice studio" — room backdrop with difficulty lighting, translucent dark panels, cream/gold type, rounded cards and green accents. The play screen uses the same warm header, sheet frame and HUD styling with a plain dark stage behind the sheet music; the sheet-music page stays white on purpose.
- Main menu: room backdrop matches the selected instrument; switching instruments fades the new room in. Instrument and Difficulty selectors accept `‹`/`›`, Left/Right arrows, or `←`/`→`; Up/Down + Enter or the mouse activates menu entries. Tab moves focus between the Instrument and Difficulty rows. Difficulty stays in sync with the exercise library and practice settings, and grades the room lighting — warm gold for Easy, neutral for Medium, cool and dimmer for Hard (tint gradient + color-adjust effect). `Load custom` opens a file picker and starts the selected MusicXML directly on the practice screen in `FIRST_NOTE` mode.
- Custom-score resume: `MainMenuView` keeps a hidden `Resume` item directly after `Load custom` (keyboard navigation skips hidden items). `Main.refreshCustomResumeMenu()` runs when the menu is shown and shows Resume when the newest entry in `SessionSettings.getRecentScores()` (populated by `rememberScore` on Load custom, persisted across launches) still exists on disk. Resume is an indented two-line button (`↳ Resume` plus the sheet filename with `.xml`/`.mxl` trimmed and center-ellipsized at a fixed 320px label width; full path is in the tooltip) and just reopens that custom score from the beginning in `FIRST_NOTE` mode — it does not restore a note position.
- Exercise library: same room style as the main menu; type/difficulty selectors support Tab + Left/Right; level tiles are chosen with arrows/mouse + Enter. Each tile shows a miniature staff sketch and a green bar for furthest progress. Levels are generated from code on demand (see `exercises/README.md`) with the current instrument's transposition. Selecting an exercise or Prima Vista always sets mode `FIRST_NOTE` and arms the run on the first note. While armed, the Play button starts a count-in (uses the configured count-in bars) and plays through; the Restart button enables after at least one note is judged and replays the way the run began (`runStartedArmed`: auto-armed runs re-arm for the first note, count-in/Play Through runs repeat that start). The summary's Restart uses the same rule. Writes `notesPlayedInRun`/`updateRunControls()` in `Main`.
- Settings menu: full-screen, shares the main menu backdrop and warm glass styling; arrow selectors for Tempo/Metronome sound/Count-in, the Note start slider card includes the 120 BPM note-value ruler, plus a Start/Stop Metronome card and a Reset to defaults button that calls `SessionSettings.resetToDefaults()` and re-syncs the UI/audio/tuner state; `Esc` or the back button leaves.
- Play-screen metronome controls live in the footer next to Play/Stop/Restart: `♩ Play click: On/Off` (also `M`) and the `BPM ▾` button that opens a popup with Tempo/Count-in/Click sound selectors. `play-click` is separate from `metro-sound`: muting calls `Metronome.setClickEnabled(false)` so beat events, cursor, scoring and count-in clicks continue; never stop/restart the metronome to mute it. Legacy `metro-sound=NONE` loads as `play-click=false` with `CLICK` retained, and sound options exclude `NONE`. Tempo is disabled in the popup while armed/running; sound updates live via `Metronome.setSound`.
- Back navigation uses one pattern: a top-left glass button with a chevron and destination (`‹ Main menu`, `‹ Exercises`, `‹ Practice`, `‹ Back`) plus `Esc`. The practice/tuner header button lives in `Main`; full-screen secondary views use `ScreenBackButton` (StackPane TOP_LEFT, margin 16/58) and keep bottom rows for hints/status only. `SettingsMenuView.setBackLabel` updates its destination. The tuner has no bottom return icon; the header back button and `Esc` return to the screen it was opened from.
- HUD: score/streak, the Prima Vista time-bonus meter under the streak, and a decorative mic meter.
- Prima Vista: the full sheet is engraved up front with fixed measure positions so reveal never reflows or moves earlier measures; the HUD bonus bar is driven live by an `AnimationTimer`.
- Completion summary: the final note's release (or a following accepted onset) closes its measured duration first. **Details** expands a selectable monospaced per-note trace.
- Tuner UI: opened from the main menu or the tuning-fork icon in the bottom-right HUD (same icon returns). Meter colors: green ±5 ¢, amber ±25 ¢, red beyond. The cutoff is drawn as a gold line on the level gauge; drag/click the gauge to change it. The Note start slider shows 120 BPM note-value marks (1/64, 1/32, 1/16, 1/8) plus a live “≈ 1/32 note at 120 BPM” readout (default 50 ms sits just under 1/32).

## Scoring internals

Live scoring currently skips rests and bases its attainable cap on pitched notes only; silence during rests is not yet judged. Offline scoring has rest slots, but the file aligner currently supplies silence for them rather than checking raw YIN detections. This avoids treating accompaniment or note decay in an exported mix as a played note, but means a note played during an offline rest is not detected as an error yet.

## Screenshot verification

Run with `-Ddemo.startup=true` to capture the main menu screen, or
`-Ddemo.screenshot=true` to auto-start a session and capture the practice view:

```bash
mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main -Ddemo.startup=true
mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main -Dexec.args="<file>" -Ddemo.screenshot=true
```

Add `-Ddemo.settings=true` to also open the settings menu, `-Ddemo.notes=true`
to paint sample green/gray/red note feedback, `-Ddemo.exercises=true` to capture
the exercise library, `-Ddemo.primaVista=true` to capture the Prima Vista
picker, `-Ddemo.tuner=true` to capture the tuner screen (with sample values),
or `-Ddemo.summary=true` to capture a fabricated completion summary. Settings,
practice feedback, tuner and summary snapshots need `-Ddemo.screenshot=true` as
well (`startup.png`, `exercises.png`, `prima-vista.png`, `scene.png` and
`summary.png` are written to `java.io.tmpdir`). The README images live in
`docs/screenshots/` (WebP, 1400×900).

## Setup background artwork

A set of AI-generated background images for the main menu lives in
`desktop/src/main/resources/com/learn2playmusic/desktop/backgrounds/`:

- `base-loft-muse-scaled.jpg` — empty cozy studio room (generic / Concert Pitch fallback)
- `instr-<instrument>.jpg` — the same room with one instrument on a stand:
  `baritone-sax`, `alto-sax`, `tenor-sax`, `soprano-sax`, `clarinet`, `trumpet`,
  `french-horn` (each also has a matching framed print of the instrument on the wall)

They are static 3:2 images (1248×832), generated offline during development with
OpenRouter's Image API (`meta/muse-image-2` for the room, `google/gemini-nano-banana-3`
for the instrument edits) using `OPENROUTER_API_KEY`. The app never calls the API or
needs the key at runtime. The exact prompts, models and reference-image chains used to
produce them are recorded in `backgrounds/PROMPTS.md`; earlier exploratory variants are
in the same folder.

## Current status and roadmap

Current status:
- ✅ MusicXML loading and rendering
- ✅ Microphone input with pitch detection
- ✅ Metronome with multiple sound variants
- ✅ Real-time scoring and streaks
- ✅ Offline audio-file scoring (MP3/WAV → length/difficulty-aware score)
- ✅ Transposing-instrument support (baritone sax: chromatic −9 + octave −1)
- ✅ Intuitive UI with all required controls
- ✅ Viewport sizing fixed (no more right-edge clipping)
- ✅ Completion summary, detailed per-note timing report, and on-demand MP3/MusicXML export

Next steps (TODO markers are in the code):
- Auto-detect tempo from the first 2 bars of audio (header currently reads the tempo from the score)
- Drive the HUD mic meter from live RMS and show cents deviation (currently decorative)
- Add a yellow "close" note color and duration scoring for Medium
- Add a dark sheet-music theme toggle (the page is intentionally white)
- Package as distributable JAR, implement drum detection support (future)
