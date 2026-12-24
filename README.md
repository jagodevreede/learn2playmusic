# Learn2Play Music - Saxophone Learning App

## Overview
A JavaFX desktop application that helps learn baritone saxophone using MusicXML sheet music. Features include:

- **MusicXML support**: Loads `.mxl` and `.xml` files with sheet music rendering
- **Generated exercise library**: 15 built-in scale, chromatic, arpeggio and octave-jump levels, grouped into exercise types with level tiles, staff previews and best-progress bars
- **Prima Vista sight-reading**: a main-menu mode with 4 register tiles (Whole / Lower / Middle / Upper), a player-selectable written range, and fresh random 16-measure Easy rounds (auto-armed on the first note; the fixed full-length sheet is revealed progressively). Progress is the best total score as a percentage of the 420-point maximum (up to 320 note points plus a 100-point time bonus; not measures reached)
- **Completion summary and export**: after a scored run's final note is released, a summary shows the score breakdown (note score and Prima Vista time bonus), good/wrong notes, pitch/timing errors, total time and note lengths. **Details** opens a per-note expected-vs-played trace with millisecond durations; **Export** saves the run's MP3 and, for Prima Vista, its exact MusicXML
- **Real-time Pitch Detection**: Uses microphone input with TarsosDSP, filtered by the selected instrument's playable range, a configurable note-level cutoff and a minimum stable-pitch hold time
- **Tuner**: equal-tempered note detection against the selected A4 reference with a cents meter
- **Metronome**: Built-in metronome with adjustable tempo and CLICK, KICK, RIMSHOT, WOODBLOCK, COWBELL sounds
- **Scoring System**: length-aware maximum (500/750/1000 by difficulty) with a live streak multiplier
- **Difficulty modes**: Easy (right note only), Medium (forgiving timing), Hard (correct tempo)
- **Performance Analysis**: Measures timing (±30ms) and pitch (±50 cents) accuracy
- **Gamification**: Score/streak tracking and saved best progress
- **First-note start**: optionally begin a scored run on your first played note instead of pressing Play Through (no count-in)
- **Temporary audio staging**: scored runs keep a private temporary WAV for on-demand export; there is no recording button, automatic MP3 saving, or saved take file

## Setup
- Java 21+ (built and tested with Zulu 25.0.3) and Maven 3.10+
- Run `mvn -q install` from the repo root before launching to build both modules
  and install `core` for the desktop module. Repeat this after changing `core`:
  `mvn -q test` builds the reactor but does not refresh the installed snapshot
  used by the standalone desktop launch.
- Launch with `mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main`

## Usage
1. The app opens on the **main menu**, drawn over a cozy practice-room
   background that matches the selected instrument. The **Instrument** row
   cycles through the supported instruments with `‹` / `›`, the Left/Right
   arrow keys, or `←`/`→`; switching fades the new room in. The selection is the
   same setting the tuner uses for written pitch and playable-range filtering,
   and is remembered between launches. A matching **Difficulty** row cycles Easy / Medium / Hard
   (Tab moves focus between the two selector rows) and stays in sync with the
   setup screen and exercise library. Difficulty also grades the room lighting —
   warm gold for Easy, neutral for Medium, cool and dimmer for Hard.
   Menu entries (use Up/Down and Enter, or the mouse): **Select exercise**
   (opens the exercise library below), **Prima Vista** (sight-reading
   practice), **Load custom** (pick a MusicXML file and open it in the setup
   screen), **Settings** (opens the full-screen settings menu in the same room
   style), **Tuner**, and **Exit**.
2. **Select exercise** opens the **Exercise library** in the same room style as
   the main menu. Switch the **Exercise type** (`Chromatic`, `Scales`,
   `Arpeggios`, `Octave jumps`) and **Difficulty** (Easy / Medium / Hard) with
   the selectors, Tab + Left/Right, then pick a numbered level tile with the
   arrows/mouse and Enter. Each tile shows
   a miniature staff sketch of the level and a green bar for the furthest
   progress reached in that level; the selected tile's preview lists title,
   written range, tempo, bars, notes and best progress. Levels are generated
   from code on demand (see `exercises/README.md`). Selecting a level generates
   it with the current instrument's transposition and goes straight to the
   **play screen**; the saved mode decides whether it starts a guided run,
   arms first-note start or opens free practice (tuner-only falls back to
   guided). Press `Esc` or `[ ‹ Main menu ]` to return.

   **Prima Vista** (from the main menu) is sight-reading practice. It opens a
   dedicated screen with a **LOWEST NOTE / HIGHEST NOTE** range selector
   (written notes, defaulting to the selected instrument's playable range and
   clamped to it) and four tiles: Whole, Lower, Middle and Upper register.
   Every run generates a new random 16-measure Easy exercise (no key signature,
   4/4 quarter notes at 72 BPM) and goes straight to the play screen auto-armed
   on the first note. The full sheet is engraved up front; notes are revealed
   two measures at a time (current + one look-ahead), and each finished measure
   fills in the next without reflowing or moving earlier measures. Intervals
   start short and grow measure by measure toward an octave, with accidentals
   introduced later in the round. Progress is the best total score as a
   percentage of the 420-point maximum: up to 320 note points plus a
   100-point time bonus (each tile keeps its own best, recorded when a round
   completes). The 16 bars of 4/4 quarter notes at 72 BPM take **53.333 s**
   (64 quarter notes); the bonus stays +100 through that ideal time and drains
   linearly to **0 at twice the ideal (106.667 s)**, measured from the first
   note's onset to the final note's release. A live bar under the streak in
   the HUD shows the remaining bonus. Pressing the play button again starts a
   fresh random round; leaving and re-selecting also generates new notes.
   Older saved Prima Vista progress is cleared once when the format migrates.
3. **Session setup** (opened by **Load custom**, or `[ Setup ]` from the play
   screen) configures everything up front:
   - **Score**: the selected generated exercise, a custom MusicXML file, or a
     recent custom file (a preview shows title, notes, bars and score tempo)
   - **Session mode**: Guided practice (count-in + play-through + scoring), Start
     on first note (scored run that begins with your first note; no count-in),
     Free practice (mic + click, no scoring) or Tuner only
   - **Start behaviour**: start the click track automatically (the microphone
     always starts with the session)
   - **Tempo & click**: auto from score or manual BPM, metronome sound, count-in
     bars (disabled in first-note mode; the saved value is kept for other modes)
   - **Difficulty & judging**: Easy / Medium / Hard
   - **Audio & hardware / Appearance**: A4 reference pitch, feedback colours,
     "remember these settings"
4. Press `[ ▶ Start session ]`; `[ Open tuner ]` works without a score.
   Settings and exercise best-progress are saved under
   `~/.learn2playmusic/settings.properties` and restored on the next launch.
   `[ Reset to defaults ]` clears them.
5. During the session the **Settings** header button opens the full-screen
   **Settings menu** — it is bound to the same settings and changes are saved
   too. It has arrow selectors for **Tempo**, **Metronome** sound and
   **Count-in**, a **Note start** slider card with the 120 BPM note-value
   ruler, and a card with **Start/Stop Metronome** (press `Esc` or the back
   button to leave). Difficulty is
   chosen in the main menu and exercise library rather than here. The
   microphone starts automatically for practice and tuner sessions; there is no
   on/off control for it.
   `[ Setup ]` in the header returns to the setup screen;
   the top-left back button (`‹ Exercises` for a generated exercise,
   `‹ Main menu` otherwise, or `Esc`) returns to the exercise library or
   main menu using the same rule as the setup screen. On setup,
   `[ ‹ Exercises ]` returns to the library when a generated exercise is
   selected, otherwise `[ ‹ Main menu ]` returns to the main menu. The tuner's
   return button and the header back button go back to the screen it was
   opened from.
6. Use `▶ Play Through` and `[ ■ Stop ]` in the bottom bar to run another exercise.
   In first-note mode the button reads `[ ● Arm first-note run ]`: press it, then
   play the first note of the piece — the click, cursor and scoring begin together
   on that onset, with no count-in. Low-confidence noise does not trigger the run,
   and the first note is judged on pitch with timing ignored. Pressing Stop while
   armed cancels the run. When the last note of the exercise has been released,
   the run stops automatically (including the click and temporary audio staging)
   and the completion summary opens; pressing Stop ends the run immediately
   without a summary. Score/streak, the Prima Vista time-bonus meter (under the
   streak) and a decorative mic meter are shown in the bottom HUD.
7. **Completion summary**: the final note's release (or a following accepted
   onset) closes its measured duration, then the summary shows final
   score/maximum, the note-score + time-bonus breakdown for Prima Vista (with
   ideal/full-bonus and zero-bonus times), good and wrong note counts,
   pitch/timing errors, best streak, total time, and average expected versus
   played note length. Easy timing is measured
   but not judged and is labelled that way. **Details** expands a selectable
   monospaced trace listing every note with expected/played pitches, MIDI
   numbers, frequencies, pitch deviation in cents, onset timing deviation in
   milliseconds, expected and played duration in milliseconds, result/reason,
   and point credit. Manual Stop, cancelled first-note runs, free practice and
   tuner sessions do not show a summary.

   While a scored run is active its microphone audio is staged to a private
   temporary WAV with no visible recording control. Pressing **Export…** in the
   completed summary chooses a destination folder and writes the encoded MP3
   (when audio was captured), plus the exact generated MusicXML for that
   Prima Vista round. Existing files are never overwritten (`name-2.mp3`,
   etc.). Closing the summary, starting another run, navigating away or quitting
   discards the temporary WAV; cancelled or manually stopped runs leave no
   exportable audio behind.

The main menu, exercise library, settings menu and play screen share a warm,
game-style "practice studio" look: a room backdrop with difficulty lighting,
translucent dark panels, cream/gold type, rounded cards and green accents. The
play screen uses a plain dark stage behind the sheet music; the sheet-music
page itself stays white on purpose.

### CLI options
Every setup option can be passed on the command line. CLI values are **one-off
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
`--count-in 0|1|2|4` (accepted but ignored in first-note mode), `--difficulty easy|medium|hard`,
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
Open it from the main menu or the tuning-fork icon in the bottom-right HUD
(the same icon returns from the tuner). The microphone starts automatically
when the tuner opens. The tuner
uses the same microphone input, finds the closest equal-tempered note using the
selected A4 reference pitch (440 Hz by default),
and shows the cents deviation on a ±50 ¢ meter: green = in tune (±5 ¢),
amber = close (±25 ¢), red = off.
Scoring is paused while the tuner is open. The note is shown as written for
the instrument picked in the dropdown (Baritone Saxophone by default; the main menu's instrument
row selects the same setting, as does `--tuner-instrument` on the CLI), while the
Hz readout stays at concert pitch.
That selection also filters the shared mic pitch stream: pitches outside the
instrument's usual playable range, frames below the note-level cutoff, and
pitch readings that do not stay stable for at least the configured note-start
time (20–250 ms, default 50 ms) are treated as silence and do not reach the
tuner or practice scorer. The cutoff is the post-gain peak level in dBFS
(default −30; range −48..0) and rejects button presses and breath noise that
would otherwise read as a quiet pitch. The level gauge shows the cutoff as
a gold line: drag it (or click anywhere on the gauge) to change the threshold;
the value is saved with the settings and can also be set with `--note-cutoff`.
The **Note start** slider sets the minimum stable-pitch time and shows the
equivalent note values at 120 BPM (1/64, 1/32, 1/16 and 1/8 marks, plus a live
“≈ 1/32 note at 120 BPM” readout, so the default 50 ms sits just under a 1/32
note). It appears on both the tuner and the Settings menu, and can also be set
with `--note-start-ms`. **Concert Pitch** leaves the range unrestricted. This
rejects impossible or brief pitches, not
environmental sounds that happen to fall within the instrument's range. The
**Mic volume** slider drives the macOS system input volume (the Sound settings
slider), so the level is set before the microphone itself clips — the gauge
warns in red when it still does. It is left as set when the app quits and
affects other apps. On other platforms the slider is unavailable; a software
gain trim after capture can be set with `--mic-gain`. The cutoff is measured
after that gain, so the gauge and cutoff line stay in the same units as the
input audio.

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

Live scoring currently skips rests and bases its attainable cap on pitched
notes only; silence during rests is not yet judged. Offline scoring has rest
slots, but the file aligner currently supplies silence for them rather than
checking raw YIN detections. This avoids treating accompaniment or note decay in
an exported mix as a played note, but means a note played during an offline rest
is not detected as an error yet.
