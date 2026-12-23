package com.learn2playmusic.core.exercise;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reusable note-pattern builders for exercises. All sequences are written in
 * complete 4/4 bars so the MusicXML writer can place barlines automatically.
 */
public final class ExercisePatterns {

    public enum Mode {
        MAJOR(new int[] { 0, 2, 4, 5, 7, 9, 11 }),
        NATURAL_MINOR(new int[] { 0, 2, 3, 5, 7, 8, 10 });

        private final int[] offsets;

        Mode(int[] offsets) {
            this.offsets = offsets;
        }
    }

    private static final String[] LETTERS = { "C", "D", "E", "F", "G", "A", "B" };
    private static final Map<String, Integer> NATURAL_PC = Map.of(
            "C", 0, "D", 2, "E", 4, "F", 5, "G", 7, "A", 9, "B", 11);
    private static final String[] SHARP_NAMES = {
            "C", "C", "D", "D", "E", "F", "F", "G", "G", "A", "A", "B" };
    private static final int[] SHARP_ALTER = {
            0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0 };
    private static final String[] FLAT_NAMES = {
            "C", "D", "D", "E", "E", "F", "G", "G", "A", "A", "B", "B" };
    private static final int[] FLAT_ALTER = {
            0, -1, 0, -1, 0, 0, -1, 0, -1, 0, -1, 0 };

    private ExercisePatterns() { }

    /** One- or two-octave scale with the held notes used by the original exercise set. */
    public static List<ExerciseNote> scale(WrittenPitch tonic, Mode mode, int octaves) {
        if (octaves != 1 && octaves != 2) {
            throw new IllegalArgumentException("Scale patterns support one or two octaves");
        }
        List<ExerciseNote> out = new ArrayList<>();
        if (octaves == 1) {
            for (int degree = 0; degree <= 7; degree++) {
                out.add(ExerciseNote.quarter(degree(tonic, mode, degree)));
            }
            for (int degree = 6; degree >= 1; degree--) {
                out.add(ExerciseNote.quarter(degree(tonic, mode, degree)));
            }
            out.add(ExerciseNote.half(degree(tonic, mode, 0)));
        } else {
            for (int degree = 0; degree <= 13; degree++) {
                out.add(ExerciseNote.quarter(degree(tonic, mode, degree)));
            }
            out.add(ExerciseNote.half(degree(tonic, mode, 14)));
            for (int degree = 13; degree >= 2; degree--) {
                out.add(ExerciseNote.quarter(degree(tonic, mode, degree)));
            }
            out.add(ExerciseNote.half(degree(tonic, mode, 1)));
            out.add(ExerciseNote.half(degree(tonic, mode, 0)));
        }
        return out;
    }

    /**
     * Chromatic run from the tonic up to the octave and back down. Ascending
     * notes use sharp spellings, descending notes use flats.
     */
    public static List<ExerciseNote> chromatic(WrittenPitch tonic, int octaves) {
        if (octaves < 1) throw new IllegalArgumentException("Octaves must be positive");
        int start = tonic.midi();
        int end = start + 12 * octaves;
        List<ExerciseNote> out = new ArrayList<>();
        out.add(ExerciseNote.quarter(tonic));
        for (int midi = start + 1; midi < end; midi++) {
            out.add(ExerciseNote.quarter(sharpPitch(midi)));
        }
        out.add(ExerciseNote.half(sharpPitch(end)));
        for (int midi = end - 1; midi > start + 1; midi--) {
            out.add(ExerciseNote.quarter(flatPitch(midi)));
        }
        out.add(ExerciseNote.half(flatPitch(start + 1)));
        out.add(ExerciseNote.half(tonic));
        return out;
    }

    /** Two-octave major arpeggio up to the top tonic and back, held at the end. */
    public static List<ExerciseNote> majorArpeggio(WrittenPitch tonic) {
        int[] up = { 0, 2, 4, 7, 9, 11, 14 };
        int[] down = { 11, 9, 7, 4, 2 };
        List<ExerciseNote> out = new ArrayList<>();
        for (int degree : up) out.add(ExerciseNote.quarter(degree(tonic, Mode.MAJOR, degree)));
        for (int degree : down) out.add(ExerciseNote.quarter(degree(tonic, Mode.MAJOR, degree)));
        out.add(ExerciseNote.whole(degree(tonic, Mode.MAJOR, 0)));
        return out;
    }

    /** One-octave minor arpeggio played up and down twice, held at the end. */
    public static List<ExerciseNote> minorArpeggio(WrittenPitch tonic) {
        int[] cycle = { 0, 2, 4, 7, 4, 2, 0, 2, 4, 7, 4, 2 };
        List<ExerciseNote> out = new ArrayList<>();
        for (int degree : cycle) {
            out.add(ExerciseNote.quarter(degree(tonic, Mode.NATURAL_MINOR, degree)));
        }
        out.add(ExerciseNote.whole(degree(tonic, Mode.NATURAL_MINOR, 0)));
        return out;
    }

    /** Steady low/high alternation on one pitch for seven pairs, then a held low note. */
    public static List<ExerciseNote> octaveJumps(WrittenPitch tonic) {
        List<ExerciseNote> out = new ArrayList<>();
        WrittenPitch high = octaveUp(tonic);
        for (int pair = 0; pair < 7; pair++) {
            out.add(ExerciseNote.quarter(tonic));
            out.add(ExerciseNote.quarter(high));
        }
        out.add(ExerciseNote.half(tonic));
        return out;
    }

    /** Octave pairs through a two-octave major scale, up then down. */
    public static List<ExerciseNote> octaveJumpsScale(WrittenPitch tonic) {
        List<ExerciseNote> out = new ArrayList<>();
        for (int degree = 0; degree <= 7; degree++) {
            WrittenPitch low = degree(tonic, Mode.MAJOR, degree);
            out.add(ExerciseNote.quarter(low));
            out.add(ExerciseNote.quarter(octaveUp(low)));
        }
        for (int degree = 7; degree >= 0; degree--) {
            WrittenPitch low = degree(tonic, Mode.MAJOR, degree);
            out.add(ExerciseNote.quarter(octaveUp(low)));
            out.add(ExerciseNote.quarter(low));
        }
        return out;
    }

    /** Chromatic octave pairs, sharp spellings up and flat spellings down. */
    public static List<ExerciseNote> octaveJumpsChromatic(WrittenPitch tonic) {
        int start = tonic.midi();
        List<ExerciseNote> out = new ArrayList<>();
        for (int midi = start; midi < start + 12; midi++) {
            out.add(ExerciseNote.quarter(sharpPitch(midi)));
            out.add(ExerciseNote.quarter(sharpPitch(midi + 12)));
        }
        out.add(ExerciseNote.half(sharpPitch(start + 12)));
        out.add(ExerciseNote.half(sharpPitch(start + 24)));
        for (int midi = start + 11; midi >= start; midi--) {
            out.add(ExerciseNote.quarter(flatPitch(midi + 12)));
            out.add(ExerciseNote.quarter(flatPitch(midi)));
        }
        return out;
    }

    private static WrittenPitch degree(WrittenPitch tonic, Mode mode, int degree) {
        int octaveShift = Math.floorDiv(degree, 7);
        int index = Math.floorMod(degree, 7);
        int targetMidi = tonic.midi() + 12 * octaveShift + mode.offsets[index];
        String step = LETTERS[Math.floorMod(letterIndex(tonic.step()) + degree, 7)];
        int octave = Math.floorDiv(targetMidi, 12) - 1;
        int naturalMidi = 12 * (octave + 1) + NATURAL_PC.get(step);
        int alter = targetMidi - naturalMidi;
        while (alter > 1) {
            octave++;
            alter -= 12;
        }
        while (alter < -1) {
            octave--;
            alter += 12;
        }
        return new WrittenPitch(step, alter, octave);
    }

    private static int letterIndex(String step) {
        for (int i = 0; i < LETTERS.length; i++) {
            if (LETTERS[i].equals(step)) return i;
        }
        throw new IllegalArgumentException("Unknown step: " + step);
    }

    private static WrittenPitch sharpPitch(int midi) {
        int pc = Math.floorMod(midi, 12);
        return new WrittenPitch(SHARP_NAMES[pc], SHARP_ALTER[pc], Math.floorDiv(midi, 12) - 1);
    }

    private static WrittenPitch flatPitch(int midi) {
        int pc = Math.floorMod(midi, 12);
        return new WrittenPitch(FLAT_NAMES[pc], FLAT_ALTER[pc], Math.floorDiv(midi, 12) - 1);
    }

    private static WrittenPitch octaveUp(WrittenPitch pitch) {
        return new WrittenPitch(pitch.step(), pitch.alter(), pitch.octave() + 1);
    }
}
