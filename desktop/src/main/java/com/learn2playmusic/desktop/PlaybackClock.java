package com.learn2playmusic.desktop;

/**
 * The single authoritative timing reference for a practice run.
 *
 * <p>The metronome stamps the exact instant of beat 1; both the sheet-music
 * play-through and the live scorer derive musical positions from that stamp.
 * This keeps the count-in and any manual tempo override in sync across audio,
 * visuals and scoring.
 *
 * <p>All timestamps use the monotonic {@link System#nanoTime()} base so that a
 * mic detection and a metronome beat can be compared directly.
 */
public final class PlaybackClock {

    private static final long NOT_STARTED = Long.MIN_VALUE;

    private volatile long beatOneNs = NOT_STARTED;
    private volatile double beatPeriodMs = 60000.0 / 60.0;
    private volatile int countInBeats = 0;

    /** Prepare a new run. Call before starting the metronome. */
    public void configure(double bpm, int countInBeats) {
        this.beatPeriodMs = 60000.0 / Math.max(1.0, bpm);
        this.countInBeats = Math.max(0, countInBeats);
        this.beatOneNs = NOT_STARTED;
    }

    /**
     * Use the exact millisecond period the metronome scheduler runs at. Using
     * the ideal fractional period would slowly drift against the real clicks.
     */
    public void setBeatPeriodMs(long periodMs) {
        this.beatPeriodMs = periodMs;
    }

    /** Called by the metronome when beat 1 actually fires. */
    public void markBeatOne(long timestampNs) {
        this.beatOneNs = timestampNs;
    }

    /**
     * Stamp beat 1 only if nothing has stamped it yet. Used when a run is
     * triggered by the player's first note: the mic timestamp wins over the
     * metronome's first tick a few milliseconds later.
     */
    public synchronized void markBeatOneIfUnset(long timestampNs) {
        if (beatOneNs == NOT_STARTED) {
            beatOneNs = timestampNs;
        }
    }

    public boolean isRunning() {
        return beatOneNs != NOT_STARTED;
    }

    public int getCountInBeats() {
        return countInBeats;
    }

    public long getBeatOneNs() {
        return beatOneNs;
    }

    /** Milliseconds elapsed since beat 1 (0 when the clock has not started). */
    public long elapsedMs(long nowNs) {
        if (!isRunning()) return 0;
        return Math.max(0, Math.round((nowNs - beatOneNs) / 1_000_000.0));
    }

    /**
     * Instant at which a note with the given absolute tick is due, expressed in
     * the same nanosecond base as mic detections. Beat 1 of the piece is
     * {@code countInBeats} beats after the clock's beat 1.
     */
    public long expectedTimeNs(int startTick, int divisions) {
        if (!isRunning()) return NOT_STARTED;
        double beatsFromMetronomeStart = countInBeats + startTick / (double) divisions;
        return beatOneNs + Math.round(beatsFromMetronomeStart * beatPeriodMs * 1_000_000.0);
    }

    /** Signed timing error in ms: positive means the note was played late. */
    public int deviationMs(long detectedNs, int startTick, int divisions) {
        if (!isRunning()) return Integer.MAX_VALUE;
        long delta = Math.round((detectedNs - expectedTimeNs(startTick, divisions)) / 1_000_000.0);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, delta));
    }
}
