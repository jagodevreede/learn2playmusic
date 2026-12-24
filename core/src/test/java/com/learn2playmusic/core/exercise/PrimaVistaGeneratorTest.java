package com.learn2playmusic.core.exercise;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimaVistaGeneratorTest {

    private static final PrimaVistaRange BARITONE_RANGE = new PrimaVistaRange(46, 90); // Bb2..F#6
    private static final PrimaVistaRange NARROW_RANGE = new PrimaVistaRange(60, 72); // C4..C5

    @Test
    void generatesSixteenFullBarsForEveryLevel() {
        for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
            Exercise exercise = PrimaVistaGenerator.generate(
                    level, BARITONE_RANGE, new Random(42));
            assertEquals(level.id(), exercise.id());
            assertEquals(PrimaVistaGenerator.MEASURE_COUNT, exercise.barCount());
            assertEquals(PrimaVistaGenerator.TOTAL_NOTES, exercise.noteCount());
            assertEquals(0, exercise.fifths(), "individual accidentals, no key signature");
            assertEquals(PrimaVistaGenerator.TEMPO_BPM, exercise.tempoBpm());
            assertTrue(exercise.title().contains(level.title()));
            for (ExerciseNote note : exercise.notes()) {
                assertEquals(ExerciseNote.QUARTER, note.ticks());
            }
        }
    }

    @Test
    void everyRunGetsFreshRandomNotes() {
        Exercise first = PrimaVistaGenerator.generate(
                PrimaVistaLevel.WHOLE, BARITONE_RANGE, new Random(1));
        Exercise second = PrimaVistaGenerator.generate(
                PrimaVistaLevel.WHOLE, BARITONE_RANGE, new Random(2));
        Exercise reproducible = PrimaVistaGenerator.generate(
                PrimaVistaLevel.WHOLE, BARITONE_RANGE, new Random(1));
        assertNotEquals(first.notes(), second.notes());
        assertEquals(first.notes(), reproducible.notes(), "same seed is reproducible for tests");
    }

    @Test
    void notesStayInTheirSelectedBand() {
        for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
            PrimaVistaBand band = BARITONE_RANGE.band(level);
            Exercise exercise = PrimaVistaGenerator.generate(
                    level, BARITONE_RANGE, new Random(7));
            for (ExerciseNote note : exercise.notes()) {
                int midi = note.pitch().midi();
                assertTrue(midi >= band.lowMidi() && midi <= band.highMidi(),
                        level + " note " + note.pitch().displayName() + " outside band");
            }
        }
    }

    @Test
    void respectsIntervalRampRepeatLimitAndNoImmediateRepeats() {
        for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
            for (long seed = 1; seed <= 30; seed++) {
                Exercise exercise = PrimaVistaGenerator.generate(
                        level, BARITONE_RANGE, new Random(seed));
                PrimaVistaBand band = BARITONE_RANGE.band(level);
                int widthSteps = naturalWidthSteps(band);
                int startCap = PrimaVistaGenerator.initialLeapCap(widthSteps);
                List<ExerciseNote> notes = exercise.notes();
                for (int measure = 1; measure <= PrimaVistaGenerator.MEASURE_COUNT; measure++) {
                    int cap = PrimaVistaGenerator.leapCap(startCap, measure);
                    Map<String, Integer> perPitch = new HashMap<>();
                    for (int pos = 0; pos < PrimaVistaGenerator.NOTES_PER_MEASURE; pos++) {
                        int index = (measure - 1) * PrimaVistaGenerator.NOTES_PER_MEASURE + pos;
                        WrittenPitch pitch = notes.get(index).pitch();
                        String key = pitch.step() + pitch.alter() + pitch.octave();
                        perPitch.merge(key, 1, Integer::sum);
                        assertTrue(perPitch.get(key) <= 2,
                                "pitch " + pitch.displayName() + " repeated more than twice");
                        if (index > 0) {
                            WrittenPitch prev = notes.get(index - 1).pitch();
                            int prevStep = diatonic(prev);
                            int step = diatonic(pitch);
                            int distance = Math.abs(step - prevStep);
                            int effectiveCap = pos == 0
                                    ? PrimaVistaGenerator.leapCap(startCap, measure)
                                    : cap;
                            assertTrue(distance >= 1,
                                    "consecutive notes must move at least one staff step");
                            assertTrue(distance <= effectiveCap,
                                    "leap " + distance + " exceeds cap " + effectiveCap
                                            + " in measure " + measure);
                        }
                    }
                }
            }
        }
    }

    @Test
    void accidentalRulesRespectUnlockOrderAndDoNotMixFlavours() {
        for (long seed = 1; seed <= 50; seed++) {
            Exercise exercise = PrimaVistaGenerator.generate(
                    PrimaVistaLevel.WHOLE, BARITONE_RANGE, new Random(seed));
            List<ExerciseNote> notes = exercise.notes();
            boolean sawFSharp = false;
            boolean sawCSharp = false;
            boolean sawBFlat = false;
            boolean sawEFlat = false;
            for (int m = 1; m <= PrimaVistaGenerator.MEASURE_COUNT; m++) {
                boolean hasSharp = false;
                boolean hasFlat = false;
                boolean hasAccidental = false;
                Set<String> spellings = new HashSet<>();
                for (int pos = 0; pos < PrimaVistaGenerator.NOTES_PER_MEASURE; pos++) {
                    WrittenPitch pitch = notes.get((m - 1) * PrimaVistaGenerator.NOTES_PER_MEASURE + pos)
                            .pitch();
                    if (m < 9) {
                        assertEquals(0, pitch.alter(), "accidental before measure 9");
                    } else if (pitch.alter() != 0) {
                        hasAccidental = true;
                        String spelling = pitch.step() + (pitch.alter() > 0 ? "#" : "b");
                        assertTrue(spelling.equals("F#") || spelling.equals("C#")
                                        || spelling.equals("Bb") || spelling.equals("Eb"),
                                "unexpected accidental " + spelling);
                        if (pitch.alter() > 0) hasSharp = true;
                        else hasFlat = true;
                        spellings.add(spelling);
                    }
                }
                assertFalse(hasSharp && hasFlat, "measure " + m + " mixes sharps and flats");
                if (m >= 9) {
                    assertTrue(hasAccidental, "every unlocked measure should contain an accidental");
                }
                if (m == 9) assertTrue(spellings.contains("F#"), "F# must appear at measure 9");
                if (m == 11) assertTrue(spellings.contains("C#"), "C# must appear at measure 11");
                if (m == 13) assertTrue(spellings.contains("Bb"), "Bb must appear at measure 13");
                if (m == 15) assertTrue(spellings.contains("Eb"), "Eb must appear at measure 15");
                if (spellings.contains("F#")) sawFSharp = true;
                if (spellings.contains("C#")) sawCSharp = true;
                if (spellings.contains("Bb")) sawBFlat = true;
                if (spellings.contains("Eb")) sawEFlat = true;
                if (m >= 9 && m < 11) {
                    assertTrue(spellings.stream().allMatch(s -> s.equals("F#")));
                }
                if (m >= 11 && m < 13) {
                    assertTrue(spellings.stream().allMatch(s -> s.equals("F#") || s.equals("C#")));
                }
            }
            assertTrue(sawFSharp && sawCSharp && sawBFlat && sawEFlat);
        }
    }

    @Test
    void worksForMinimumWidthRangeAndEveryRegister() {
        for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
            for (long seed = 1; seed <= 20; seed++) {
                Exercise exercise = PrimaVistaGenerator.generate(
                        level, NARROW_RANGE, new Random(seed));
                PrimaVistaBand band = NARROW_RANGE.band(level);
                assertEquals(PrimaVistaGenerator.TOTAL_NOTES, exercise.noteCount());
                for (ExerciseNote note : exercise.notes()) {
                    int midi = note.pitch().midi();
                    assertTrue(midi >= band.lowMidi() && midi <= band.highMidi());
                }
            }
        }
    }

    @Test
    void adaptiveLeapCapUsesBandWidthAndOctaveCeiling() {
        assertEquals(1, PrimaVistaGenerator.initialLeapCap(7));
        assertEquals(2, PrimaVistaGenerator.initialLeapCap(14));
        assertEquals(3, PrimaVistaGenerator.initialLeapCap(25));
        assertEquals(3, PrimaVistaGenerator.initialLeapCap(33));
        assertEquals(3, PrimaVistaGenerator.leapCap(3, 1));
        assertEquals(4, PrimaVistaGenerator.leapCap(3, 2));
        assertEquals(7, PrimaVistaGenerator.leapCap(3, 5));
        assertEquals(7, PrimaVistaGenerator.leapCap(1, 7));
        assertEquals(7, PrimaVistaGenerator.leapCap(1, 16));
    }

    @Test
    void minimumWidthRangesStillGenerateEveryLevel() {
        for (int span = 1; span <= 3; span++) {
            for (int low = 60; low <= 72; low++) {
                PrimaVistaRange range = new PrimaVistaRange(low, low + span);
                for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
                    for (long seed = 1; seed <= 4; seed++) {
                        Exercise exercise = PrimaVistaGenerator.generate(
                                level, range, new Random(seed));
                        assertEquals(PrimaVistaGenerator.TOTAL_NOTES, exercise.noteCount());
                        List<ExerciseNote> notes = exercise.notes();
                        for (int i = 0; i < notes.size(); i++) {
                            int midi = notes.get(i).pitch().midi();
                            assertTrue(midi >= range.lowMidi() && midi <= range.highMidi(),
                                    "note outside chosen range " + range);
                            if (i > 0) {
                                assertNotEquals(notes.get(i - 1).pitch(), notes.get(i).pitch(),
                                        "consecutive notes must not repeat exactly");
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void rangeValidationAndBands() {
        assertThrows(IllegalArgumentException.class, () -> new PrimaVistaRange(60, 60));
        PrimaVistaRange range = new PrimaVistaRange(46, 90);
        int nextExpected = 46;
        Map<PrimaVistaLevel, PrimaVistaBand> bands = new EnumMap<>(PrimaVistaLevel.class);
        for (PrimaVistaLevel level : List.of(PrimaVistaLevel.LOWER, PrimaVistaLevel.MIDDLE,
                PrimaVistaLevel.UPPER)) {
            PrimaVistaBand band = range.band(level);
            assertEquals(nextExpected, band.lowMidi());
            assertTrue(band.highMidi() >= band.lowMidi());
            nextExpected = band.highMidi() + 1;
            bands.put(level, band);
        }
        assertEquals(91, nextExpected);
        assertEquals(range.band(PrimaVistaLevel.WHOLE).lowMidi(), 46);
        assertEquals(range.band(PrimaVistaLevel.WHOLE).highMidi(), 90);
        assertEquals(PrimaVistaRange.clamp(20, 30, 46, 90).lowMidi(), 46);
        assertEquals(PrimaVistaRange.clamp(20, 30, 46, 90).highMidi(), 47);
        // A one-step range gives all register choices the same two notes.
        PrimaVistaRange tiny = new PrimaVistaRange(60, 61);
        for (PrimaVistaLevel level : List.of(PrimaVistaLevel.LOWER, PrimaVistaLevel.MIDDLE,
                PrimaVistaLevel.UPPER)) {
            assertEquals(60, tiny.band(level).lowMidi());
            assertEquals(61, tiny.band(level).highMidi());
        }
    }

    @Test
    void minimumSpanRangesExpandEveryBandToTwoNaturals() {
        for (int low = 60; low <= 72; low++) {
            PrimaVistaRange range = new PrimaVistaRange(low, low + 3);
            for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
                PrimaVistaBand band = range.band(level);
                assertTrue(PrimaVistaRange.naturalCount(band.lowMidi(), band.highMidi()) >= 2,
                        level + " band should keep at least two naturals in " + range);
                assertTrue(band.lowMidi() >= range.lowMidi());
                assertTrue(band.highMidi() <= range.highMidi());
            }
        }
    }

    @Test
    void movingOneSelectorPushesTheOtherWhenSpanWouldBeTooSmall() {
        PrimaVistaRange range = new PrimaVistaRange(46, 50);
        assertEquals(new PrimaVistaRange(48, 50), range.withLow(48, 46, 90));
        assertEquals(new PrimaVistaRange(50, 51), range.withLow(50, 46, 90));
        assertEquals(new PrimaVistaRange(46, 47), range.withHigh(47, 46, 90));
        PrimaVistaRange nearTop = new PrimaVistaRange(87, 90);
        assertEquals(new PrimaVistaRange(89, 90), nearTop.withLow(90, 46, 90));

        PrimaVistaRange wide = new PrimaVistaRange(60, 90);
        assertEquals(new PrimaVistaRange(60, 61), wide.withHigh(61, 46, 90));
        assertEquals(new PrimaVistaRange(59, 90), wide.withLow(59, 46, 90));
    }

    private static int diatonic(WrittenPitch pitch) {
        return PrimaVistaGenerator.diatonicIndex(pitch.octave(), letterIndex(pitch.step()));
    }

    private static int letterIndex(String step) {
        String letters = "CDEFGAB";
        return letters.indexOf(step);
    }

    private static int naturalWidthSteps(PrimaVistaBand band) {
        int low = -1;
        int high = -1;
        for (int octave = 0; octave <= 8; octave++) {
            for (int i = 0; i < 7; i++) {
                int midi = 12 * (octave + 1) + new int[] { 0, 2, 4, 5, 7, 9, 11 }[i];
                if (midi < band.lowMidi() || midi > band.highMidi()) continue;
                int idx = PrimaVistaGenerator.diatonicIndex(octave, i);
                if (low < 0) low = idx;
                high = idx;
            }
        }
        return high - low;
    }
}
