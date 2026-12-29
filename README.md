# Learn2Play Music - Saxophone Learning App

## Overview
A JavaFX desktop application that helps learn baritone saxophone using MusicXML sheet music. Features include:

- **MusicXML support**: Loads `.mxl` and `.xml` files with sheet music rendering
- **Generated exercise library**: 15 built-in scale, chromatic, arpeggio and octave-jump levels, grouped into exercise types with level tiles, staff previews and best-progress bars
- **Prima Vista sight-reading**: a main-menu mode with 4 register tiles (Whole / Lower / Middle / Upper), a player-selectable written range, and fresh random 16-measure Easy rounds (auto-armed on the first note; the fixed full-length sheet is revealed progressively). Progress is the best total score as a percentage of the 420-point maximum (up to 320 note points plus a 100-point time bonus; not measures reached)
- **Completion summary and export**: after a scored run's final note is released (or when Stop ends a running exercise), a summary shows the score breakdown (note score and Prima Vista time bonus), good/wrong notes, pitch/timing errors, total time and note lengths. **Details** opens a per-note expected-vs-played trace with millisecond durations; **Export** saves the run's MP3 and, for Prima Vista, its exact MusicXML; **Restart** starts the exercise again from the beginning
- **Real-time Pitch Detection**: Uses microphone input with TarsosDSP, filtered by the selected instrument's playable range, a configurable note-level cutoff and a minimum stable-pitch hold time
- **Tuner**: equal-tempered note detection against the selected A4 reference with a cents meter
- **Metronome**: Built-in metronome with a one-click **Play click: On/Off** toggle and a **BPM ▾** popup (tempo, count-in, click sound) right on the play screen; CLICK, KICK, RIMSHOT, WOODBLOCK and COWBELL sounds. Press **M** to toggle the click
- **Scoring System**: length-aware maximum (500/750/1000 by difficulty) with a live streak multiplier
- **Difficulty modes**: Easy (right note only), Medium (forgiving timing), Hard (correct tempo)
- **Performance Analysis**: Measures timing (±30ms) and pitch (±50 cents) accuracy
- **Gamification**: Score/streak tracking and saved best progress
- **First-note start**: optionally begin a scored run on your first played note instead of pressing Play Through (no count-in)
- **Temporary audio staging**: scored runs keep a private temporary WAV for on-demand export; there is no recording button, automatic MP3 saving, or saved take file

## Screenshots

| Main menu | Exercise library |
| --- | --- |
| ![Main menu](docs/screenshots/main-menu.webp) | ![Exercise library](docs/screenshots/exercises.webp) |
| **Prima Vista** | **Practice screen** |
| ![Prima Vista sight-reading picker](docs/screenshots/prima-vista.webp) | ![Practice screen with note feedback](docs/screenshots/practice.webp) |
| **Settings** | **Tuner** |
| ![Settings menu](docs/screenshots/settings.webp) | ![Tuner screen](docs/screenshots/tuner.webp) |

![Completion summary](docs/screenshots/summary.webp)

## Download

Download the latest build for your platform from the rolling
[`latest` release](https://github.com/jagodevreede/learn2playmusic/releases/tag/latest):

| Platform | Download |
| --- | --- |
| Intel macOS | [Learn2PlayMusic-osx-x86_64-1.0.0-SNAPSHOT.dmg](https://github.com/jagodevreede/learn2playmusic/releases/download/latest/Learn2PlayMusic-osx-x86_64-1.0.0-SNAPSHOT.dmg) |
| Apple Silicon macOS | [Learn2PlayMusic-osx-aarch64-1.0.0-SNAPSHOT.dmg](https://github.com/jagodevreede/learn2playmusic/releases/download/latest/Learn2PlayMusic-osx-aarch64-1.0.0-SNAPSHOT.dmg) |
| Linux x86_64 | [Learn2PlayMusic-linux-x86_64-1.0.0-SNAPSHOT.tar.gz](https://github.com/jagodevreede/learn2playmusic/releases/download/latest/Learn2PlayMusic-linux-x86_64-1.0.0-SNAPSHOT.tar.gz) |
| Linux ARM64 | [Learn2PlayMusic-linux-aarch64-1.0.0-SNAPSHOT.tar.gz](https://github.com/jagodevreede/learn2playmusic/releases/download/latest/Learn2PlayMusic-linux-aarch64-1.0.0-SNAPSHOT.tar.gz) |
| Windows x86_64 | [Learn2PlayMusic-windows-x86_64-1.0.0-SNAPSHOT.zip](https://github.com/jagodevreede/learn2playmusic/releases/download/latest/Learn2PlayMusic-windows-x86_64-1.0.0-SNAPSHOT.zip) |

The downloads are self-contained and include Java. On macOS, extract the DMG
and drag the app to Applications. On Linux, extract the `.tar.gz` and run
`Learn2PlayMusic/bin/Learn2PlayMusic`. On Windows, extract the `.zip` and run
`Learn2PlayMusic\Learn2PlayMusic.exe`. See
[Build a self-contained desktop app](#build-a-self-contained-desktop-app) for
build details and unsigned-app warnings.

## Setup
- Java 25+ (built and tested with Zulu 25.0.3) and Maven 3.10+
- `mvn -q test` builds the reactor but does not refresh the installed snapshot
  used by the standalone desktop launch.
- Launch with `mvn -am -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main`

### Latest main build

Every push to `main` (except markdown-only changes) runs the automatically
triggered **Latest Build** workflow. It builds all five platforms from the
current `1.0.0-SNAPSHOT` Maven version and JReleaser updates the rolling
prerelease tagged `latest` with the DMGs, Linux `.tar.gz` archives, Windows
`.zip` and their SHA-256 checksum. Concurrent runs cancel older ones. Trigger
it manually from Actions → Latest Build → Run workflow. The bundle version is
`1.0.0`; change the snapshot version in the root POM (format `x.y.z-SNAPSHOT`,
first number at least 1) to publish a new snapshot version.

### Publish a GitHub release

Run the manually triggered **Release** workflow from the GitHub Actions tab
and enter a version such as `1.0.0` (no leading `v`; the first number must be
at least 1). The workflow builds all five platform packages and runs JReleaser
1.27.0, which creates tag `v<version>` and a GitHub release named
`Learn2Play Music <version>` containing the packages and their SHA-256
checksum. Configuration lives in `jreleaser.yml`.

## Usage
1. **Main menu**: choose **Instrument** and **Difficulty** (Easy / Medium /
   Hard) with the arrow keys or the `‹` / `›` selectors; the selections stay in
   sync with the rest of the app and are remembered between launches. Menu
   entries: **Select exercise**, **Prima Vista**, **Load custom**, **Resume**
   (shown under **Load custom** after a custom score has been loaded),
   **Settings**, **Tuner**, and **Exit**.
2. **Select exercise** opens the **Exercise library**. Pick an **Exercise
   type** (`Chromatic`, `Scales`, `Arpeggios`, `Octave jumps`), a **Difficulty**
   and a numbered level tile. Each tile shows a staff preview and the furthest
   progress reached in that level; the selected tile's preview lists title,
   written range, tempo, bars, notes and best progress. Selecting a level
   generates it with the current instrument's transposition and goes straight
   to the play screen, auto-armed on the first note. Press `Esc` or the
   top-left `‹ Main menu` button to return.

   **Prima Vista** is sight-reading practice. Pick a written **LOWEST NOTE /
   HIGHEST NOTE** range (clamped to the instrument's playable range) and one of
   four register tiles: Whole, Lower, Middle or Upper. Every run generates a new
   random 16-measure Easy exercise (no key signature, 4/4 quarter notes at
   72 BPM) and goes straight to the play screen auto-armed on the first note.
   Notes are revealed as you progress, two measures at a time, with intervals
   and accidentals growing harder later in the round. Progress is the best
   total score as a percentage of the 420-point maximum: up to 320 note points
   plus a 100-point time bonus, recorded when a round completes. The bonus is
   full up to the ideal **53.333 s** and drains linearly to **0 at twice the
   ideal (106.667 s)**, measured from the first note's onset to the final
   note's release. Pressing the play button again, or leaving and re-selecting,
   generates a new round. Older saved Prima Vista progress is cleared once when
   the format migrates.
3. **Load custom** opens a MusicXML file picker and starts the selected score
   straight on the play screen, auto-armed on the first note. The app remembers
   the last custom score; an indented **↳ Resume** entry appears directly under
   **Load custom** with the sheet name (`.xml`/`.mxl` trimmed and long names
   center-ellipsized), and reopens that score from the beginning, auto-armed on
   the first note.
4. **Settings** opens the full-screen **Settings menu**: **Tempo** (auto or
   manual BPM), **Metronome** sound, **Count-in** bars, a **Note start** slider,
   and **Start/Stop Metronome**. Difficulty is chosen in the main menu and
   exercise library rather than here. **Reset to defaults** restores all saved
   settings to their built-in values. The microphone starts automatically for
   practice and tuner sessions; there is no on/off control for it. Settings and
   exercise best-progress are saved under
   `~/.learn2playmusic/settings.properties` and restored on the next launch.
   Secondary screens use a top-left glass back button with a chevron and
   destination (`‹ Main menu`, `‹ Exercises`, `‹ Back`); `Esc` and the back
   button return to where you came from (exercise library for a generated
   exercise, otherwise the main menu).
5. During a session the **Settings** header button opens the same full-screen
   settings menu.
6. Use `▶ Play Through`, `[ ■ Stop ]` and `[ ↻ Restart ]` to run, stop or
   restart an exercise. Beside them, `[ ♩ Play click: On/Off ]` mutes or unmutes
   the click during play (also **M**; beat timing, the cursor and count-in stay
   active, and count-in clicks remain audible), while `[ 80 BPM ▾ ]` opens a
   compact popup for **Tempo**, **Count-in** and **Click sound**. Tempo is locked
   during a run; count-in applies to the next run and sound changes apply live.
   Exercises and Prima Vista always start in first-note
   mode: the play screen is armed automatically and waits for your first note,
   after which the click, cursor and scoring begin together on that onset.
   Low-confidence noise does not trigger the run, and the first note is judged
   on pitch with timing ignored. While armed, the Play button becomes
   `[ ▶ Start count-in ]` (or `[ ▶ Start now ]` with 0 count-in bars) to play a
   count-in and start immediately. After at least one note has been played,
   `[ ↻ Restart ]` resets the run the same way it began: an auto-armed run
   simply re-arms for the first note (even with count-in bars configured),
   while a run started with Play Through/count-in starts that way again.
   Pressing Stop while armed cancels the run. When the last note is released the
   run stops automatically and opens the completion summary; pressing Stop
   during a running exercise also opens the same summary for the notes judged
   so far. The HUD shows score/streak and, in Prima Vista, the remaining time
   bonus.
7. **Completion summary** (also shown when a running exercise is stopped early)
   shows final score/maximum, the Prima Vista note-score + time-bonus breakdown
   (with ideal/full-bonus and zero-bonus times), good and wrong note counts,
   pitch/timing errors, best streak, total time, and average expected versus
   played note length. Easy timing is measured but not judged and is labelled
   that way. **Details** expands a per-note trace with expected/played pitches,
   MIDI numbers, frequencies, pitch deviation in cents, onset timing deviation
   and note durations in milliseconds, result/reason, and point credit.
   **Restart** closes the summary and starts the exercise again the same way
   it began (re-arming an auto-armed run or repeating count-in/Play Through;
   Prima Vista generates a fresh round and re-arms). Cancelled first-note runs,
   free practice and tuner sessions do not show a summary; a stopped early run
   does not earn a Prima Vista time bonus or update best progress.

   Scored runs stage microphone audio to a private temporary WAV (there is no
   recording control). **Export…** in the summary writes the encoded MP3 (when
   audio was captured) and, for Prima Vista, that round's exact MusicXML to a
   chosen folder; existing files are never overwritten (`name-2.mp3`, etc.).
   Closing the summary, starting another run, navigating away or quitting
   discards the temporary WAV; cancelled first-note runs leave no exportable
   audio behind.

### CLI options
Every session option can be passed on the command line. CLI values are **one-off
overrides**: they are applied for that launch only and are not saved, unless you
edit that field in the UI. Run with `--help` for the full list.

```bash
mvn -q exec:java -pl desktop \
  -Dexec.mainClass=com.learn2playmusic.desktop.Main \
  -Dexec.args="--score flight-of-the-bumblebee...mxl --difficulty hard \
    --tempo 144 --metro-sound COWBELL --count-in 4 --mode guided --autostart"
```

Common options: `--score <file>` (also accepted as a positional argument),
`--mode guided|free|first-note|tuner`, `--tempo auto|<bpm>`, `--metro-sound CLICK|KICK|RIMSHOT|WOODBLOCK|COWBELL|NONE`,
`--play-click[=false]` (click during play; count-in stays audible), `--count-in 0|1|2|4` (used by Start count-in and count-in restarts), `--difficulty easy|medium|hard`,
`--start-click[=false]`, `--feedback[=false]`,
`--note-cutoff <dbfs>` (note-level cutoff −48..0, default −30 dBFS),
`--note-start-ms <ms>` (minimum stable pitch before a note counts, 20–250 ms, default 50 ms),
`--theme light|dark`, `--zoom fit|<percent>`, `--ref-pitch <hz>`, `--autostart`,
`--reset-settings`, `--no-save`, `--settings-file <path>`. Placeholder options
(mic device, adjustable judging windows, dark theme, fixed zoom) are still
accepted but not wired up yet; their unfinished UI rows are not shown.

MuseScore exports are lightly pre-processed before engraving: long editorial
`slurring may be omitted...` notes that overlap the staff are removed, and when
the file only has playback tempo (`<sound tempo=...>`) a visible `♩ = N` mark
is engraved (merged with an `Allegro`-style tempo word in the first measure
when present).

### Tuner screen
Open it from the main menu or the tuning-fork icon in the bottom-right HUD.
Use the top-left back button or `Esc` to return to the screen you came from.
The microphone starts automatically. The tuner finds the closest
equal-tempered note using the selected A4 reference pitch (440 Hz by default)
and shows the cents deviation on a ±50 ¢ meter: green = in tune (±5 ¢),
amber = close (±25 ¢), red = off. Scoring is paused while the tuner is open.
The note is shown as written for the selected instrument (Baritone Saxophone
by default; synced with the main menu and `--tuner-instrument`), while the Hz
readout stays at concert pitch.

The same microphone stream filters out pitches outside the instrument's
playable range, frames below the note-level cutoff, and readings that do not
stay stable for the configured note-start time (20–250 ms, default 50 ms);
filtered audio is treated as silence and does not reach the tuner or practice
scorer. The cutoff is the post-gain peak level in dBFS (default −30; range
−48..0) and rejects button presses and breath noise. Drag or click the level
gauge to change it; the value is saved with settings and can also be set with
`--note-cutoff`. The **Note start** slider appears on both the tuner and the
Settings menu and can also be set with `--note-start-ms`. **Concert Pitch**
leaves the range unrestricted.

The **Mic volume** slider drives the macOS system input volume (set before the
microphone clips; the gauge warns red if it still does), is left as set when
the app quits, and affects other apps. On other platforms the slider is
unavailable; a software gain trim after capture can be set with `--mic-gain`.
The cutoff is measured after that gain.

## Scoring
The attainable maximum depends on both **difficulty** and **piece length**:

| Difficulty | Max score (full-length piece) |
| --- | --- |
| Easy | 500 |
| Medium | 750 |
| Hard | 1000 |

A piece is considered full-length at 100 notes; shorter pieces scale down
proportionally (e.g. a 10-note exercise caps at 100 on Hard, 50 on Easy).
This is why a 1000 is much harder to earn on a long, two-page score than on a
short exercise.

The cap is only reached when **every note is good** and the **streak is unbroken**.
Points are spread across the notes and multiplied by the current streak
(×1.00 → ×2.00, +0.05 per consecutive correct note), so one mistake both costs
quality and breaks the multiplier — the maximum cannot be reached early.

- **Easy** (default): only the correct note matters, regardless of timing.
  Right notes are colored **green** on the sheet. On a wrong note the expected
  score note turns **gray** and the detected pitch is drawn as a **red**
  notehead in its place on the staff. The red cursor does not follow the
  metronome; it stays on the current note and steps forward as each note is
  played.
- **Medium**: right note with a forgiving onset window (±250ms full, ±500ms max).
  Note duration checking is still a TODO.
- **Hard**: right note at the right time (±30ms full, ±150ms max) — the "real tempo" rule.
- Pitch: ±50¢ full credit, falls to 0 by ±200¢ (Easy uses ±50¢ as the pass window).

## Build a self-contained desktop app

On macOS or Linux with JDK 25+ (which includes `jpackage`; built and tested with JDK 25) and Maven:

```bash
./scripts/package-desktop.sh
```

On Windows in PowerShell with JDK 25+ (built and tested with JDK 25) and Maven:

```powershell
./scripts/package-windows.ps1
```

Each build targets the host OS and architecture. Users do not need Java.

| Host | Output under `target/package/` |
| --- | --- |
| Intel macOS | `Learn2PlayMusic-osx-x86_64-1.0.0.dmg` |
| Apple Silicon macOS | `Learn2PlayMusic-osx-aarch64-1.0.0.dmg` |
| Linux x86_64 | `Learn2PlayMusic-linux-x86_64-1.0.0.tar.gz` — extract and run `Learn2PlayMusic/bin/Learn2PlayMusic` |
| Linux ARM64 | `Learn2PlayMusic-linux-aarch64-1.0.0.tar.gz` — extract and run `Learn2PlayMusic/bin/Learn2PlayMusic` |
| Windows x86_64 | `Learn2PlayMusic-windows-x86_64-1.0.0.zip` — extract and run `Learn2PlayMusic\Learn2PlayMusic.exe` |

The unpacked app image is also left in `target/package/` (`Learn2PlayMusic.app`
on macOS, `Learn2PlayMusic` on Windows and Linux).

- `APP_VERSION` defaults to `1.0.0` (macOS requires the first bundle-version
  component to be at least 1); override with `APP_VERSION=1.2.3`.
  `ARTIFACT_VERSION` changes only the artifact filename (defaults to
  `APP_VERSION`; pass e.g. `1.2.3-SNAPSHOT` to keep a snapshot suffix while the
  bundle version stays numeric). Use `SKIP_ARCHIVE=1` for an app image only,
  or `SKIP_TESTS=1` to skip tests.
- The builds are self-contained but unsigned. On macOS Gatekeeper may require
  allowing a downloaded app under System Settings → Privacy & Security; on
  Windows SmartScreen may show a warning. On first microphone use the OS asks
  for microphone permission. Linux ARM64 uses JavaFX's provided (not
  officially supported) aarch64 artifacts; there is no Windows ARM64 build.
