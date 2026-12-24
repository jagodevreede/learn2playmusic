package com.learn2playmusic.core.exercise;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Generates one random 16-measure Prima Vista (Easy) exercise for a register
 * level and written range.
 *
 * <p>Rules (Easy):
 * <ul>
 *   <li>16 measures of 4/4 quarter notes (4 notes per measure, no rests).</li>
 *   <li>Consecutive notes move by at most an octave (7 diatonic staff steps).</li>
 *   <li>The leap cap starts adaptively with the selected band's width and
 *       grows by one step per measure until the octave ceiling.</li>
 *   <li>No accidentals before measure 9; F♯ unlocks at 9, C♯ at 11, B♭ at 13
 *       and E♭ at 15. A measure never mixes sharps and flats, and every
 *       measure from 9 on contains at least one accidental of its flavour.</li>
 *   <li>No exact pitch appears more than twice in a measure, and two
 *       consecutive notes never repeat the same staff position.</li>
 * </ul>
 */
public final class PrimaVistaGenerator {

    /** Fixed-round length. Change here to change every Prima Vista level. */
    public static final int MEASURE_COUNT = 16;
    public static final int NOTES_PER_MEASURE = 4;
    public static final int TOTAL_NOTES = MEASURE_COUNT * NOTES_PER_MEASURE;
    /** Initial number of revealed measures: the current measure plus one look-ahead. */
    public static final int VISIBLE_MEASURES = 2;
    public static final int TEMPO_BPM = 72;
    public static final int MAX_LEAP_STEPS = 7; // octave in diatonic steps
    public static final int MAX_SAME_PITCH_PER_MEASURE = 2;
    public static final int FIRST_ACCIDENTAL_MEASURE = 9; // 1-based

    private static final String[] LETTERS = { "C", "D", "E", "F", "G", "A", "B" };
    private static final int[] NATURAL_SEMITONES = { 0, 2, 4, 5, 7, 9, 11 };
    private static final String[] SHARP_NAMES = {
            "C", "C", "D", "D", "E", "F", "F", "G", "G", "A", "A", "B" };
    private static final int[] SHARP_ALTERS = { 0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0 };
    private static final double ACCIDENTAL_PROBABILITY = 0.40;
    private static final int MAX_MEASURE_ATTEMPTS = 500;

    private enum Flavour { NONE, SHARP, FLAT }

    private record PitchOption(WrittenPitch pitch, int diatonic, boolean natural,
                               Flavour flavour, String accidentalKey) {
        boolean isAccidental() {
            return !natural;
        }
    }

    private PrimaVistaGenerator() { }

    /** Generate a fresh random exercise; callers pass a new {@link Random} for every run. */
    public static Exercise generate(PrimaVistaLevel level, PrimaVistaRange range, Random random) {
        if (level == null || range == null || random == null) {
            throw new IllegalArgumentException("Prima Vista generation needs level, range and random");
        }
        PrimaVistaBand band = range.band(level);
        List<PitchOption> naturals = naturalPitches(band);
        boolean chromaticFallback = naturals.size() < 2;
        List<PitchOption> basePool = chromaticFallback ? chromaticPitches(band) : naturals;
        if (basePool.size() < 2) {
            throw new IllegalArgumentException("Selected register has too few playable notes");
        }
        int widthSteps = basePool.get(basePool.size() - 1).diatonic()
                - basePool.get(0).diatonic();
        int startCap = initialLeapCap(widthSteps);

        List<ExerciseNote> notes = new ArrayList<>(TOTAL_NOTES);
        PitchOption previous = null;

        for (int measure = 1; measure <= MEASURE_COUNT; measure++) {
            int leapCap = leapCap(startCap, measure);
            Flavour flavour = chromaticFallback
                    ? Flavour.NONE : chooseFlavour(measure, band, random);
            List<PitchOption> accidentalPool = switch (flavour) {
                case NONE -> List.of();
                case SHARP -> sharpPitches(band, measure);
                case FLAT -> flatPitches(band, measure);
            };
            List<PitchOption> requiredNew = chromaticFallback
                    ? List.of() : requiredNewPitches(measure, flavour, band);
            List<PitchOption> accidentalTaste = chromaticFallback
                    ? basePool : taste(naturals, accidentalPool, flavour);

            List<PitchOption> measureNotes = generateMeasure(
                    measure, accidentalTaste, basePool,
                    accidentalPool, requiredNew, previous, leapCap, random,
                    chromaticFallback ? 0 : 1);
            for (PitchOption option : measureNotes) {
                notes.add(ExerciseNote.quarter(option.pitch()));
            }
            previous = measureNotes.get(measureNotes.size() - 1);
        }

        return new Exercise(level.id(), "Prima Vista \u2013 " + level.title(),
                TEMPO_BPM, 0, notes);
    }

    /** Measure-1 leap cap: ~1/8 of the band width in steps, clamped to 1..3. */
    static int initialLeapCap(int widthSteps) {
        int start = (int) Math.round(Math.max(0, widthSteps) / 8.0);
        return Math.max(1, Math.min(3, start));
    }

    static int leapCap(int startCap, int measure) {
        return Math.min(MAX_LEAP_STEPS, startCap + measure - 1);
    }

    /** Flavour for a measure, respecting the gradual unlock schedule. */
    private static Flavour chooseFlavour(int measure, PrimaVistaBand band, Random random) {
        if (measure < FIRST_ACCIDENTAL_MEASURE) return Flavour.NONE;
        boolean hasSharp = !sharpPitches(band, measure).isEmpty();
        boolean hasFlat = !flatPitches(band, measure).isEmpty();
        if (!hasSharp && !hasFlat) return Flavour.NONE;
        // Forced introduction bars so the newly unlocked accidental shows up.
        if ((measure == 13 || measure == 15) && hasFlat) return Flavour.FLAT;
        if (measure < 13) return hasSharp ? Flavour.SHARP : Flavour.NONE;
        if (hasFlat && hasSharp) return random.nextBoolean() ? Flavour.FLAT : Flavour.SHARP;
        return hasFlat ? Flavour.FLAT : Flavour.SHARP;
    }

    /** Accidentals of the requested flavour unlocked by this measure. */
    private static List<PitchOption> sharpPitches(PrimaVistaBand band, int measure) {
        List<PitchOption> out = new ArrayList<>();
        if (measure >= 9) out.addAll(accidentalPitches(band, "F", 1, "F#"));
        if (measure >= 11) out.addAll(accidentalPitches(band, "C", 1, "C#"));
        return out;
    }

    private static List<PitchOption> flatPitches(PrimaVistaBand band, int measure) {
        List<PitchOption> out = new ArrayList<>();
        if (measure >= 13) out.addAll(accidentalPitches(band, "B", -1, "Bb"));
        if (measure >= 15) out.addAll(accidentalPitches(band, "E", -1, "Eb"));
        return out;
    }

    private static List<PitchOption> requiredNewPitches(int measure, Flavour flavour,
                                                         PrimaVistaBand band) {
        if (flavour == Flavour.SHARP) {
            if (measure == 9) return accidentalPitches(band, "F", 1, "F#");
            if (measure == 11) return accidentalPitches(band, "C", 1, "C#");
        } else if (flavour == Flavour.FLAT) {
            if (measure == 13) return accidentalPitches(band, "B", -1, "Bb");
            if (measure == 15) return accidentalPitches(band, "E", -1, "Eb");
        }
        return List.of();
    }

    private static List<PitchOption> taste(List<PitchOption> naturals,
                                            List<PitchOption> accidentals, Flavour flavour) {
        if (flavour == Flavour.NONE || accidentals.isEmpty()) return naturals;
        return accidentals;
    }

    private static List<PitchOption> naturalPitches(PrimaVistaBand band) {
        List<PitchOption> out = new ArrayList<>();
        for (int octave = 0; octave <= 8; octave++) {
            for (int i = 0; i < LETTERS.length; i++) {
                int midi = 12 * (octave + 1) + NATURAL_SEMITONES[i];
                if (midi < band.lowMidi() || midi > band.highMidi()) continue;
                out.add(new PitchOption(WrittenPitch.of(LETTERS[i], octave),
                        diatonicIndex(octave, i), true, Flavour.NONE, null));
            }
        }
        return out;
    }

    /** All chromatic pitches in a band, used only when the band has fewer than two naturals. */
    private static List<PitchOption> chromaticPitches(PrimaVistaBand band) {
        List<PitchOption> out = new ArrayList<>();
        for (int midi = band.lowMidi(); midi <= band.highMidi(); midi++) {
            int pc = Math.floorMod(midi, 12);
            int octave = Math.floorDiv(midi, 12) - 1;
            WrittenPitch pitch = new WrittenPitch(SHARP_NAMES[pc], SHARP_ALTERS[pc], octave);
            out.add(new PitchOption(pitch,
                    diatonicIndex(octave, letterIndex(pitch.step())),
                    pitch.alter() == 0, Flavour.NONE, null));
        }
        return out;
    }

    private static List<PitchOption> accidentalPitches(PrimaVistaBand band, String step,
                                                        int alter, String key) {
        int letter = letterIndex(step);
        List<PitchOption> out = new ArrayList<>();
        for (int octave = 0; octave <= 8; octave++) {
            WrittenPitch pitch = new WrittenPitch(step, alter, octave);
            int midi = pitch.midi();
            if (midi < band.lowMidi() || midi > band.highMidi()) continue;
            out.add(new PitchOption(pitch, diatonicIndex(octave, letter), false,
                    alter > 0 ? Flavour.SHARP : Flavour.FLAT, key));
        }
        return out;
    }

    private static List<PitchOption> generateMeasure(int measure, List<PitchOption> accidentalTaste,
                                                      List<PitchOption> naturals,
                                                      List<PitchOption> accidentals,
                                                      List<PitchOption> requiredNew,
                                                      PitchOption previous, int leapCap,
                                                      Random random,
                                                      int minimumStepDistance) {
        for (int attempt = 0; attempt < MAX_MEASURE_ATTEMPTS; attempt++) {
            List<PitchOption> chosen = new ArrayList<>(NOTES_PER_MEASURE);
            Map<WrittenPitch, Integer> counts = new HashMap<>();
            PitchOption prev = previous;
            boolean possible = true;
            for (int pos = 0; pos < NOTES_PER_MEASURE; pos++) {
                boolean preferAccidental = !accidentals.isEmpty()
                        && random.nextDouble() < ACCIDENTAL_PROBABILITY;
                List<PitchOption> primary = preferAccidental ? accidentalTaste : naturals;
                List<PitchOption> secondary = preferAccidental ? naturals : accidentalTaste;
                PitchOption next = pick(primary, prev, leapCap, counts, random,
                        minimumStepDistance);
                if (next == null) {
                    next = pick(secondary, prev, leapCap, counts, random, minimumStepDistance);
                }
                if (next == null) {
                    possible = false;
                    break;
                }
                chosen.add(next);
                counts.merge(next.pitch(), 1, Integer::sum);
                prev = next;
            }
            if (!possible) continue;
            if (!accidentals.isEmpty() && chosen.stream().noneMatch(PitchOption::isAccidental)) {
                continue;
            }
            if (!requiredNew.isEmpty()
                    && chosen.stream().noneMatch(requiredNew::contains)) {
                continue;
            }
            return chosen;
        }
        throw new IllegalStateException(
                "Could not generate Prima Vista measure " + measure + " within constraints");
    }

    private static PitchOption pick(List<PitchOption> pool, PitchOption prev, int leapCap,
                                     Map<WrittenPitch, Integer> counts, Random random,
                                     int minimumStepDistance) {
        List<PitchOption> candidates = new ArrayList<>();
        for (PitchOption option : pool) {
            if (counts.getOrDefault(option.pitch(), 0) >= MAX_SAME_PITCH_PER_MEASURE) continue;
            if (prev != null) {
                if (option.pitch().equals(prev.pitch())) continue;
                int distance = Math.abs(option.diatonic() - prev.diatonic());
                if (distance < minimumStepDistance || distance > leapCap) continue;
            }
            candidates.add(option);
        }
        if (candidates.isEmpty()) return null;
        return candidates.get(random.nextInt(candidates.size()));
    }

    /**
     * Written staff position, ignoring accidentals: C4 = 28, D4 = 29, etc.
     * A difference of 1 is a second, 2 a third, ... 7 an octave.
     */
    static int diatonicIndex(int octave, int letterIndex) {
        return octave * 7 + letterIndex;
    }

    private static int letterIndex(String step) {
        for (int i = 0; i < LETTERS.length; i++) {
            if (LETTERS[i].equals(step)) return i;
        }
        throw new IllegalArgumentException("Unknown step: " + step);
    }
}
