package com.learn2playmusic.core.exercise;

/**
 * A contiguous written-pitch range for Prima Vista. Bounds are inclusive named
 * (written) MIDI notes, independent of the selected instrument's transposition.
 */
public record PrimaVistaRange(int lowMidi, int highMidi) {

    /** Smallest span the range selector allows: one step between lowest and highest note. */
    public static final int MIN_SPAN_SEMITONES = 1;

    /** Fallback bounds for Concert Pitch, which has no instrument range of its own. */
    public static final int CONCERT_FALLBACK_LOW_MIDI = 36;  // C2
    public static final int CONCERT_FALLBACK_HIGH_MIDI = 84; // C6

    public PrimaVistaRange {
        if (lowMidi < 0 || lowMidi > 127 || highMidi < 0 || highMidi > 127) {
            throw new IllegalArgumentException("Written MIDI range out of bounds");
        }
        if (highMidi - lowMidi < MIN_SPAN_SEMITONES) {
            throw new IllegalArgumentException(
                    "Prima Vista range must span at least " + MIN_SPAN_SEMITONES + " semitones");
        }
    }

    /** Clamp requested bounds into the instrument bounds, keeping the minimum span. */
    public static PrimaVistaRange clamp(int requestedLow, int requestedHigh,
                                        int boundsLow, int boundsHigh) {
        int lo = Math.min(boundsLow, boundsHigh);
        int hi = Math.max(boundsLow, boundsHigh);
        int minSpan = Math.min(MIN_SPAN_SEMITONES, hi - lo);
        int low = Math.max(lo, Math.min(requestedLow, hi - minSpan));
        int high = Math.max(low + minSpan, Math.min(requestedHigh, hi));
        return new PrimaVistaRange(low, high);
    }

    /**
     * Move the lower bound. If that would leave less than the minimum span,
     * the upper bound is pushed up with it when the instrument range allows.
     */
    public PrimaVistaRange withLow(int requestedLow, int boundsLow, int boundsHigh) {
        int loBound = Math.min(boundsLow, boundsHigh);
        int hiBound = Math.max(boundsLow, boundsHigh);
        int desired = Math.max(loBound, Math.min(requestedLow, hiBound - MIN_SPAN_SEMITONES));
        int newHigh = highMidi;
        if (desired > newHigh - MIN_SPAN_SEMITONES) {
            newHigh = Math.min(hiBound, desired + MIN_SPAN_SEMITONES);
        }
        int newLow = Math.min(desired, newHigh - MIN_SPAN_SEMITONES);
        return new PrimaVistaRange(newLow, newHigh);
    }

    /**
     * Move the upper bound. If that would leave less than the minimum span,
     * the lower bound is pushed down with it when the instrument range allows.
     */
    public PrimaVistaRange withHigh(int requestedHigh, int boundsLow, int boundsHigh) {
        int loBound = Math.min(boundsLow, boundsHigh);
        int hiBound = Math.max(boundsLow, boundsHigh);
        int desired = Math.max(loBound + MIN_SPAN_SEMITONES,
                Math.min(requestedHigh, hiBound));
        int newLow = lowMidi;
        if (desired < newLow + MIN_SPAN_SEMITONES) {
            newLow = Math.max(loBound, desired - MIN_SPAN_SEMITONES);
        }
        int newHigh = Math.max(desired, newLow + MIN_SPAN_SEMITONES);
        return new PrimaVistaRange(newLow, newHigh);
    }

    public int spanSemitones() {
        return highMidi - lowMidi;
    }

    /**
     * Split this range into one of the four Prima Vista bands. Very narrow
     * ranges expand an otherwise too-small third just enough to keep at least
     * two natural notes in every band (bands may overlap when the whole range
     * is tiny).
     */
    public PrimaVistaBand band(PrimaVistaLevel level) {
        if (level == PrimaVistaLevel.WHOLE) {
            return new PrimaVistaBand(lowMidi, highMidi);
        }
        int total = highMidi - lowMidi + 1;
        if (total < 3) {
            return new PrimaVistaBand(lowMidi, highMidi);
        }
        int lowerCount = total / 3;
        int middleCount = (total - lowerCount) / 2;
        int bandLow;
        int bandHigh;
        switch (level) {
            case LOWER -> {
                bandLow = lowMidi;
                bandHigh = lowMidi + lowerCount - 1;
            }
            case MIDDLE -> {
                bandLow = lowMidi + lowerCount;
                bandHigh = lowMidi + lowerCount + middleCount - 1;
            }
            case UPPER -> {
                bandLow = lowMidi + lowerCount + middleCount;
                bandHigh = highMidi;
            }
            default -> throw new IllegalStateException();
        }
        return expandToTwoNaturals(bandLow, bandHigh);
    }

    private PrimaVistaBand expandToTwoNaturals(int bandLow, int bandHigh) {
        int low = Math.max(lowMidi, bandLow);
        int high = Math.min(highMidi, bandHigh);
        while (naturalCount(low, high) < 2) {
            boolean expanded = false;
            if (high < highMidi) {
                high++;
                expanded = true;
            }
            if (naturalCount(low, high) < 2 && low > lowMidi) {
                low--;
                expanded = true;
            }
            if (!expanded) break;
        }
        return new PrimaVistaBand(low, high);
    }

    static int naturalCount(int lowMidi, int highMidi) {
        int count = 0;
        for (int midi = lowMidi; midi <= highMidi; midi++) {
            int pc = Math.floorMod(midi, 12);
            if (pc == 0 || pc == 2 || pc == 4 || pc == 5
                    || pc == 7 || pc == 9 || pc == 11) {
                count++;
            }
        }
        return count;
    }
}
