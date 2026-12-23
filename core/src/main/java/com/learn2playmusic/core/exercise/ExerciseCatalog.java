package com.learn2playmusic.core.exercise;

import java.util.List;
import java.util.Optional;

/**
 * Built-in exercise library. Levels are data in code; the MusicXML files under
 * the user's cache are generated from these definitions on demand.
 */
public final class ExerciseCatalog {

    private static final List<ExerciseFamily> FAMILIES = List.of(
            new ExerciseFamily("chromatic", "Chromatic",
                    "Semitone runs up and down, with sharps going up and flats coming back.",
                    List.of(
                            level("chromatic/one-octave",
                                    "Chromatic Scale (One Octave)", 72, 0,
                                    ExercisePatterns.chromatic(WrittenPitch.of("C", 4), 1)),
                            level("chromatic/two-octaves",
                                    "Chromatic Scale (Two Octaves)", 72, 0,
                                    ExercisePatterns.chromatic(WrittenPitch.of("C", 4), 2)))),
            new ExerciseFamily("scales", "Scales",
                    "Major and natural minor scales, one and two octaves.",
                    List.of(
                            level("scales/c-major",
                                    "C Major Scale", 72, 0,
                                    ExercisePatterns.scale(WrittenPitch.of("C", 4),
                                            ExercisePatterns.Mode.MAJOR, 1)),
                            level("scales/g-major",
                                    "G Major Scale", 72, 1,
                                    ExercisePatterns.scale(WrittenPitch.of("G", 4),
                                            ExercisePatterns.Mode.MAJOR, 1)),
                            level("scales/d-major",
                                    "D Major Scale", 72, 2,
                                    ExercisePatterns.scale(WrittenPitch.of("D", 4),
                                            ExercisePatterns.Mode.MAJOR, 1)),
                            level("scales/f-major",
                                    "F Major Scale", 72, -1,
                                    ExercisePatterns.scale(WrittenPitch.of("F", 4),
                                            ExercisePatterns.Mode.MAJOR, 1)),
                            level("scales/bb-major",
                                    "B\u266D Major Scale", 72, -2,
                                    ExercisePatterns.scale(new WrittenPitch("B", -1, 4),
                                            ExercisePatterns.Mode.MAJOR, 1)),
                            level("scales/a-natural-minor",
                                    "A Natural Minor Scale", 72, 0,
                                    ExercisePatterns.scale(WrittenPitch.of("A", 4),
                                            ExercisePatterns.Mode.NATURAL_MINOR, 1)),
                            level("scales/d-natural-minor",
                                    "D Natural Minor Scale", 72, -1,
                                    ExercisePatterns.scale(WrittenPitch.of("D", 4),
                                            ExercisePatterns.Mode.NATURAL_MINOR, 1)),
                            level("scales/c-major-two-octaves",
                                    "C Major Scale (Two Octaves)", 72, 0,
                                    ExercisePatterns.scale(WrittenPitch.of("C", 4),
                                            ExercisePatterns.Mode.MAJOR, 2)))),
            new ExerciseFamily("arpeggios", "Arpeggios",
                    "Broken chords across one or two octaves.",
                    List.of(
                            level("arpeggios/c-major",
                                    "C Major Arpeggio", 72, 0,
                                    ExercisePatterns.majorArpeggio(WrittenPitch.of("C", 4))),
                            level("arpeggios/a-minor",
                                    "A Minor Arpeggio", 72, 0,
                                    ExercisePatterns.minorArpeggio(WrittenPitch.of("A", 4))))),
            new ExerciseFamily("octave-jumps", "Octave Jumps",
                    "Wide low-to-high leaps for range and breath control.",
                    List.of(
                            level("octave-jumps/c",
                                    "Octave Jumps - C", 60, 0,
                                    ExercisePatterns.octaveJumps(WrittenPitch.of("C", 4))),
                            level("octave-jumps/c-scale",
                                    "Octave Jumps - C Scale", 60, 0,
                                    ExercisePatterns.octaveJumpsScale(WrittenPitch.of("C", 4))),
                            level("octave-jumps/chromatic",
                                    "Octave Jumps - Chromatic", 60, 0,
                                    ExercisePatterns.octaveJumpsChromatic(
                                            WrittenPitch.of("C", 4))))));

    private ExerciseCatalog() { }

    private static Exercise level(String id, String title, int tempoBpm, int fifths,
                                  List<ExerciseNote> notes) {
        return new Exercise(id, title, tempoBpm, fifths, notes);
    }

    public static List<ExerciseFamily> families() {
        return FAMILIES;
    }

    public static List<Exercise> allExercises() {
        return FAMILIES.stream().flatMap(family -> family.levels().stream()).toList();
    }

    public static Optional<Exercise> find(String id) {
        if (id == null) return Optional.empty();
        for (ExerciseFamily family : FAMILIES) {
            for (Exercise level : family.levels()) {
                if (level.id().equals(id)) return Optional.of(level);
            }
        }
        return Optional.empty();
    }

    public static int levelNumber(Exercise exercise) {
        for (ExerciseFamily family : FAMILIES) {
            int index = family.levels().indexOf(exercise);
            if (index >= 0) return index + 1;
        }
        return 0;
    }
}
