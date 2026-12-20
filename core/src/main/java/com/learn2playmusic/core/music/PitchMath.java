package com.learn2playmusic.core.music;

/**
 * Equal-tempered pitch conversions around an A4 reference frequency.
 *
 * <p>MIDI 69 is A4; the default reference is 440 Hz. All conversions treat
 * frequency 0 (or negative) as "no pitch" and return {@code -1} for note
 * lookups and {@code NaN} for continuous values.
 */
public final class PitchMath {

    public static final double DEFAULT_REFERENCE_HZ = 440.0;
    public static final int A4_MIDI = 69;
    private static final double LN_2 = Math.log(2.0);

    private PitchMath() { }

    public static double midiToFrequency(double midiNote) {
        return midiToFrequency(midiNote, DEFAULT_REFERENCE_HZ);
    }

    public static double midiToFrequency(double midiNote, double referenceA4Hz) {
        if (!Double.isFinite(midiNote) || !Double.isFinite(referenceA4Hz)
                || referenceA4Hz <= 0) return Double.NaN;
        return referenceA4Hz * Math.pow(2.0, (midiNote - A4_MIDI) / 12.0);
    }

    /** Continuous MIDI note number for a frequency, or NaN for invalid input. */
    public static double frequencyToMidi(double frequencyHz) {
        return frequencyToMidi(frequencyHz, DEFAULT_REFERENCE_HZ);
    }

    public static double frequencyToMidi(double frequencyHz, double referenceA4Hz) {
        if (!Double.isFinite(frequencyHz) || frequencyHz <= 0
                || !Double.isFinite(referenceA4Hz) || referenceA4Hz <= 0) return Double.NaN;
        return A4_MIDI + 12.0 * Math.log(frequencyHz / referenceA4Hz) / LN_2;
    }

    /** Nearest MIDI note number, or -1 for invalid input. */
    public static int frequencyToNearestMidi(double frequencyHz) {
        return frequencyToNearestMidi(frequencyHz, DEFAULT_REFERENCE_HZ);
    }

    public static int frequencyToNearestMidi(double frequencyHz, double referenceA4Hz) {
        double midi = frequencyToMidi(frequencyHz, referenceA4Hz);
        return Double.isNaN(midi) ? -1 : (int) Math.round(midi);
    }

    /** Cents deviation from the nearest equal-tempered note (positive = sharp). */
    public static double centsFromNearest(double frequencyHz, double referenceA4Hz) {
        double midi = frequencyToMidi(frequencyHz, referenceA4Hz);
        if (Double.isNaN(midi)) return Double.NaN;
        return (midi - Math.round(midi)) * 100.0;
    }

    /** Signed cents between two frequencies (positive when {@code frequencyHz} is higher). */
    public static double centsBetween(double frequencyHz, double referenceHz) {
        if (!Double.isFinite(frequencyHz) || frequencyHz <= 0
                || !Double.isFinite(referenceHz) || referenceHz <= 0) return Double.NaN;
        return 1200.0 * Math.log(frequencyHz / referenceHz) / LN_2;
    }
}
