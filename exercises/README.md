# Basic Playing Exercises

A set of 15 MusicXML exercises for baritone saxophone, ready to load in Learn2Play Music
via **[ Load Score ]** or the CLI. Each file is a compressed MusicXML (`.mxl`) with one
monophonic part in treble clef, 4/4 time, and the baritone-saxophone transposition
(written C4 sounds E♭2). All exercises stay in the comfortable written range **C4–C6**
(no low A or altissimo).

| # | File | Exercise | Written range | Tempo | Measures | Notes |
|---|------|----------|---------------|-------|----------|-------|
| 1 | `01-chromatic-scale-one-octave.mxl` | Chromatic Scale (One Octave) | C4–C5 | ♩ = 72 | 7 | 25 |
| 2 | `02-chromatic-scale-two-octaves.mxl` | Chromatic Scale (Two Octaves) | C4–C6 | ♩ = 72 | 13 | 49 |
| 3 | `03-c-major-scale.mxl` | C Major Scale | C4–C5 | ♩ = 72 | 4 | 15 |
| 4 | `04-g-major-scale.mxl` | G Major Scale | G4–G5 | ♩ = 72 | 4 | 15 |
| 5 | `05-d-major-scale.mxl` | D Major Scale | D4–D5 | ♩ = 72 | 4 | 15 |
| 6 | `06-f-major-scale.mxl` | F Major Scale | F4–F5 | ♩ = 72 | 4 | 15 |
| 7 | `07-bb-major-scale.mxl` | B♭ Major Scale | B♭4–B♭5 | ♩ = 72 | 4 | 15 |
| 8 | `08-a-natural-minor-scale.mxl` | A Natural Minor Scale | A4–A5 | ♩ = 72 | 4 | 15 |
| 9 | `09-d-natural-minor-scale.mxl` | D Natural Minor Scale | D4–D5 | ♩ = 72 | 4 | 15 |
| 10 | `10-c-major-scale-two-octaves.mxl` | C Major Scale (Two Octaves) | C4–C6 | ♩ = 72 | 8 | 29 |
| 11 | `11-c-major-arpeggio.mxl` | C Major Arpeggio | C4–C6 | ♩ = 72 | 4 | 13 |
| 12 | `12-a-minor-arpeggio.mxl` | A Minor Arpeggio | A4–A5 | ♩ = 72 | 4 | 13 |
| 13 | `13-octave-jumps-c.mxl` | Octave Jumps - C | C4–C5 | ♩ = 60 | 4 | 15 |
| 14 | `14-octave-jumps-c-scale.mxl` | Octave Jumps - C Scale | C4–C6 | ♩ = 60 | 8 | 32 |
| 15 | `15-octave-jumps-chromatic.mxl` | Octave Jumps - Chromatic | C4–C6 | ♩ = 60 | 13 | 50 |

## What's in them

- **Chromatic scales** — start on C, go up by semitones and back down. Ascending notes
  are spelled with sharps, descending notes with flats.
- **Scales** — ascend one octave in quarter notes, descend, and hold the final tonic as
  a half note. The two-octave C major scale also holds the top C as a half note.
- **Arpeggios** — C major spans two octaves and ends on a whole-note low C; A minor moves
  through A–C–E across an octave and ends on a whole-note A.
- **Octave jumps** — steady low/high alternation on C, octave pairs through the C major
  scale (up and down), and chromatic octave pairs (up with sharps, down with flats).

"Notes" counts note events as the scorer sees them (a held half/whole note counts as one
note), so it is also the note count used for the length-aware score cap.

## Loading

From the app, press **[ Load Score ]** and pick any file in this folder. From the CLI:

```bash
mvn -q exec:java -pl desktop \
  -Dexec.mainClass=com.learn2playmusic.desktop.Main \
  -Dexec.args="../exercises/03-c-major-scale.mxl --mode guided --difficulty easy"
```
