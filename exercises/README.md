# Exercise Library

The 15 starter exercises are no longer checked in as MusicXML files. They are
defined in code and generated on demand in the app's **Select exercise** library:

- `core/src/main/java/com/learn2playmusic/core/exercise/ExerciseCatalog.java` — the types and level order
- `ExercisePatterns.java` — reusable scale, chromatic, arpeggio and octave-jump builders
- `ExerciseMusicXml.java` — writes valid MusicXML 4.0 for the existing parser/engraver

When a level is selected, the app writes its MusicXML to
`~/.learn2playmusic/exercises/<type>/<level>.xml` (for example
`~/.learn2playmusic/exercises/scales/c-major.xml`) with the current
instrument's transposition. Generated scores are not added to the recent-scores
list.

## Levels

| Type | Level | Exercise | Written range | Tempo | Measures | Notes |
|---|-------|----------|---------------|-------|----------|-------|
| Chromatic | 1 | Chromatic Scale (One Octave) | C4–C5 | ♩ = 72 | 7 | 25 |
| Chromatic | 2 | Chromatic Scale (Two Octaves) | C4–C6 | ♩ = 72 | 13 | 49 |
| Scales | 1 | C Major Scale | C4–C5 | ♩ = 72 | 4 | 15 |
| Scales | 2 | G Major Scale | G4–G5 | ♩ = 72 | 4 | 15 |
| Scales | 3 | D Major Scale | D4–D5 | ♩ = 72 | 4 | 15 |
| Scales | 4 | F Major Scale | F4–F5 | ♩ = 72 | 4 | 15 |
| Scales | 5 | B♭ Major Scale | B♭4–B♭5 | ♩ = 72 | 4 | 15 |
| Scales | 6 | A Natural Minor Scale | A4–A5 | ♩ = 72 | 4 | 15 |
| Scales | 7 | D Natural Minor Scale | D4–D5 | ♩ = 72 | 4 | 15 |
| Scales | 8 | C Major Scale (Two Octaves) | C4–C6 | ♩ = 72 | 8 | 29 |
| Arpeggios | 1 | C Major Arpeggio | C4–C6 | ♩ = 72 | 4 | 13 |
| Arpeggios | 2 | A Minor Arpeggio | A4–A5 | ♩ = 72 | 4 | 13 |
| Octave jumps | 1 | Octave Jumps - C | C4–C5 | ♩ = 60 | 4 | 15 |
| Octave jumps | 2 | Octave Jumps - C Scale | C4–C6 | ♩ = 60 | 8 | 32 |
| Octave jumps | 3 | Octave Jumps - Chromatic | C4–C6 | ♩ = 60 | 13 | 50 |

All levels are written in treble clef, 4/4, in the written range C4–C6 for the
selected instrument. Ranges above are written pitches; the app applies the
selected instrument's transposition when generating the XML.

## Progress bars

Each tile keeps the furthest point reached in a play-through as a percentage of
the exercise's notes (judged notes, right or wrong). The best value is saved in
`~/.learn2playmusic/settings.properties` under `exercise-progress` and never
moves backwards. Pressing Stop midway keeps partial progress; playing the last
note fills the bar to 100%.

## Adding levels

Add or extend a family in `ExerciseCatalog` using a builder from
`ExercisePatterns`, or compose an `Exercise` directly from complete four-beat
bars. The library UI reads the families and levels automatically and the
generated MusicXML continues to be validated by the parser tests. No `.mxl` file
needs to be committed.
