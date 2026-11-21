# Learn2PlayMusic - Saxophone Learning App

## Overview
A JavaFX desktop application that helps learn baritone saxophone using MusicXML sheet music. Features include:

- **MusicXML Support**: Loads .mxl and .xml files with sheet music rendering
- **Real-time Pitch Detection**: Uses microphone input with TarsosDSP for saxophone detection
- **Metronome**: Built-in metronome with adjustable tempo for timing practice
- **Sound Variants**: CLICK, KICK, RIMSHOT, WOODBLOCK, COWBELL sounds
- **Scoring System**: length-aware maximum (500/750/1000 by difficulty) with a live streak multiplier
- **Difficulty modes**: Easy (right note only), Medium (forgiving timing), Hard (correct tempo)
- **Performance Analysis**: Measures timing (±30ms) and pitch (±50 cents) accuracy
- **Gamification**: Score/streak tracking for motivation

## Setup
- Java 25+ (Zulu 25.0.3) and Maven 3.10+
- Run `mvn -q compile -pl desktop` to build
- Launch with `mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main`

## Usage
1. Click `[ Load Score ]` in the header to open a MusicXML file
2. Click `[ Settings ]` to open the settings panel:
   - Tempo (auto from score, or manual override), metronome sound, count-in bars, difficulty
   - Microphone and metronome start/stop controls
- The mic icon in the bottom-right HUD is clickable: grey with a red slash when
  off, green when on (tooltip / accessible text reflect the state)
   - Placeholder rows (marked `TODO`) for dark sheet theme and adjustable windows
3. Use `▶ Play Through` and `[ ■ Stop ]` in the bottom bar to run the exercise
4. Score/streak and a decorative mic meter are shown in the bottom HUD

The UI uses a dark rounded "practice studio" theme like the reference screenshot;
the sheet-music page itself stays white on purpose.

MuseScore exports are lightly pre-processed before engraving: long editorial
`slurring may be omitted...` notes that overlap the staff are removed, and when
the file only has playback tempo (`<sound tempo=...>`) a visible `♩ = N` mark
is engraved (merged with any existing `Allegro`-style tempo words).

### Tuner screen
Click the tuning-fork icon in the bottom-right HUD (the same icon returns from
the tuner). The microphone starts automatically at launch. The tuner
uses the same microphone input, finds the closest equal-tempered note (A4 = 440 Hz),
and shows the cents deviation on a ±50 ¢ meter: green = in tune (±5 ¢),
amber = close (±25 ¢), red = off. Stop/Start controls remain in the tuner footer.
Scoring is paused while the tuner is open.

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
  Right notes are colored **green** on the sheet, wrong notes **red**.
- **Medium**: right note with a forgiving onset window (±250ms full, ±500ms max).
  Note duration checking is still a TODO.
- **Hard**: right note at the right time (±30ms full, ±150ms max) — the "real tempo" rule.
- Pitch: ±50¢ full credit, falls to 0 by ±200¢ (Easy uses ±50¢ as the pass window).

## Audio-file Scoring (unit test / offline)
`FilePitchDetector` runs YIN pitch detection over an MP3/WAV file, aligns detections to the score's expected note start times (nearest-in-time detection matching expected MIDI), and scores via `ScoringEngine`. It handles transposing instruments (e.g., baritone sax = down 21 semitones) automatically from the MusicXML `<transpose>` element. The included fixture (`the b on sax.mxl` + `.wav`) yields a perfect score up to the cap for its length and difficulty.

## Architecture
- **core module**: Pure Java library for parsing and scoring
- **desktop module**: JavaFX UI with sheet music rendering and audio input
- **TarsosDSP**: Used for low-latency microphone capture and pitch detection

## Screenshot Verification
Run with `-Ddemo.screenshot=true` to capture a screenshot for verification:
```
mvn -q exec:java -pl desktop -Dexec.mainClass=com.learn2playmusic.desktop.Main -Dexec.args="<file>" -Ddemo.screenshot=true
```
Add `-Ddemo.settings=true` to also open the settings panel, `-Ddemo.notes=true`
to paint sample green/red note feedback, or `-Ddemo.tuner=true` to capture the
tuner screen (with sample values).

## Current Status
✅ MusicXML loading and rendering
✅ Microphone input with pitch detection  
✅ Metronome with multiple sound variants  
✅ Real-time scoring and streaks  
✅ Offline audio-file scoring (MP3/WAV → length/difficulty-aware score)  
✅ Transposing-instrument support (baritone sax: chromatic −9 + octave −1)  
✅ Intuitive UI with all required controls  
✅ Viewport sizing fixed (no more right-edge clipping)  

## Next Steps (TODO markers are in the code)
- Auto-detect tempo from the first 2 bars of audio (header currently reads the tempo from the score)
- Drive the HUD mic meter from live RMS and show cents deviation (currently decorative)
- Add a yellow "close" note color and duration scoring for Medium
- Add a dark sheet-music theme toggle (the page is intentionally white)
- Package as distributable JAR, implement drum detection support (future)