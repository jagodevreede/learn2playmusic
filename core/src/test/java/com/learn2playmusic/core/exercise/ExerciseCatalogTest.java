package com.learn2playmusic.core.exercise;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseCatalogTest {

    @Test
    void catalogueHasFourFamiliesAndFifteenUniqueLevels() {
        List<ExerciseFamily> families = ExerciseCatalog.families();
        assertEquals(List.of("Chromatic", "Scales", "Arpeggios", "Octave Jumps"),
                families.stream().map(ExerciseFamily::title).toList());
        assertEquals(List.of(2, 8, 2, 3),
                families.stream().map(family -> family.levels().size()).toList());
        assertEquals(15, ExerciseCatalog.allExercises().size());

        Set<String> ids = new HashSet<>();
        for (Exercise exercise : ExerciseCatalog.allExercises()) {
            assertTrue(ids.add(exercise.id()), "duplicate id " + exercise.id());
            assertTrue(exercise.noteCount() > 0);
            assertTrue(exercise.rangeLabel().length() > 3);
        }
    }

    @Test
    void levelNumberIsPositionWithinItsFamily() {
        assertEquals(1, ExerciseCatalog.levelNumber(ExerciseCatalog.find("chromatic/one-octave").orElseThrow()));
        assertEquals(1, ExerciseCatalog.levelNumber(ExerciseCatalog.find("scales/c-major").orElseThrow()));
        assertEquals(8, ExerciseCatalog.levelNumber(ExerciseCatalog.find("scales/c-major-two-octaves").orElseThrow()));
        assertEquals(3, ExerciseCatalog.levelNumber(ExerciseCatalog.find("octave-jumps/chromatic").orElseThrow()));
    }

    @Test
    void incompleteBarsAreRejected() {
        WrittenPitch c4 = WrittenPitch.of("C", 4);
        assertThrows(IllegalArgumentException.class, () -> new Exercise(
                "test/short", "Short", 80, 0, List.of(ExerciseNote.quarter(c4))));
        assertThrows(IllegalArgumentException.class, () -> new Exercise(
                "test/barline", "Barline", 80, 0,
                List.of(ExerciseNote.half(c4), ExerciseNote.whole(c4))));
    }

    @Test
    void writtenPitchMidiUsesC4AsSixty() {
        assertEquals(60, WrittenPitch.of("C", 4).midi());
        assertEquals(61, new WrittenPitch("C", 1, 4).midi());
        assertEquals(70, new WrittenPitch("B", -1, 4).midi());
        assertEquals("B\u266D4", new WrittenPitch("B", -1, 4).displayName());
    }
}
