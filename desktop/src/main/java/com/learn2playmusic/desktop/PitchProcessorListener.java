package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoreTracker;
import com.learn2playmusic.core.scoring.ScoringEngine;
import com.learn2playmusic.core.scoring.ScoredNote;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Listener that converts mic pitch detections into scored notes and reports a
 * running score/streak to the UI.
 * <p>
 * Each detected pitch is matched against the next expected {@link Note}. The
 * timing deviation is measured relative to the performance start (set via
 * {@link #startPerformance()}, typically when the metronome starts).
 */
public class PitchProcessorListener implements MicInput.PitchListener {

    /** Callback so the UI can show live score + streak. */
    public interface UiCallback {
        void onScoreUpdate(double score, int streak, int maxStreak);

        /** Fired for every detected note so the sheet can show green/red feedback. */
        default void onNoteResult(int noteIndex, boolean correct) { }

        /** Fired when a new performance starts so old note colors can be cleared. */
        default void onPerformanceReset() { }
    }

    /** Minimum probability to accept a pitch reading (0..1). */
    private static final double MIN_PROBABILITY = 0.70;

    /** Minimum gap between accepted note onsets (ms) — avoids re-triggering on a held note. */
    private static final long MIN_ONSET_GAP_MS = 90;

    private final Score score;
    private final List<Note> expectedNotes = new ArrayList<>();
    private final AtomicInteger noteIndex = new AtomicInteger(0);

    private volatile long performanceStartMs = 0;
    private volatile long lastAcceptedMs = 0;
    private volatile int acceptedCount = 0;

    private volatile ScoreTracker tracker;
    private UiCallback uiCallback;
    /** While the tuner screen is active the practice scorer must ignore mic frames. */
    private volatile boolean enabled = true;
    /** Selected judging rules; easy (pitch only) is the default. */
    private volatile Difficulty difficulty = Difficulty.EASY;

    public PitchProcessorListener(Score score) {
        this.score = score;
        for (Note note : score.getNotes()) {
            expectedNotes.add(note);
        }
        startPerformance();
    }

    public void setUiCallback(UiCallback cb) {
        this.uiCallback = cb;
    }

    /** Enable/disable scoring (used when switching to the tuner screen). */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** Choose how strictly a performance is judged (also resets the score). */
    public void setDifficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        startPerformance();
    }

    /** Reset the clock to "now" so timing deviations are relative to the performance start. */
    public void startPerformance() {
        this.performanceStartMs = System.currentTimeMillis();
        this.lastAcceptedMs = 0;
        this.acceptedCount = 0;
        this.noteIndex.set(0);
        this.tracker = new ScoreTracker(expectedNotes.size(), difficulty);
        if (uiCallback != null) {
            uiCallback.onPerformanceReset();
        }
        notifyUi();
    }

    @Override
    public void onPitchDetected(double frequencyHz, double confidence, long timestampMs) {
        if (!enabled) return;
        // Ignore unpitched / low-confidence frames (e.g. breath noise, silence).
        if (!isPitched(confidence) || frequencyHz <= 0) {
            return;
        }
        // Onset debounce: don't re-fire on the same held note.
        if (lastAcceptedMs != 0 && (timestampMs - lastAcceptedMs) < MIN_ONSET_GAP_MS) {
            return;
        }

        int midiNote = noteFromFrequency(frequencyHz);

        int idx = noteIndex.getAndIncrement();
        if (idx >= expectedNotes.size()) {
            return;
        }

        Note expected = expectedNotes.get(idx);
        int expectedMidi = expected.midiNote;

        // Timing deviation relative to performance start.
        int timingMsDeviation = 0;
        if (performanceStartMs > 0 && expected.startTick > 0) {
            double msPerQuarter = 60000.0 / score.getTempoBpm();
            double expectedStartMs = expected.startTick * (msPerQuarter / score.getDivisions());
            long relativeMs = timestampMs - performanceStartMs;
            timingMsDeviation = (int) Math.round(relativeMs - expectedStartMs);
        }

        // Pitch deviation in cents (100 cents = 1 semitone = 1 MIDI step).
        int pitchCentsDeviation = 0;
        if (expectedMidi >= 0 && midiNote >= 0) {
            pitchCentsDeviation = (midiNote - expectedMidi) * 100;
        }

        ScoredNote scored = ScoringEngine.evaluate(expected,
                (int) Math.min(Integer.MAX_VALUE, timestampMs - performanceStartMs),
                midiNote, pitchCentsDeviation, timingMsDeviation, difficulty);

        tracker.add(scored);
        if (scored.wasCorrect) {
            acceptedCount++;
            lastAcceptedMs = timestampMs;
        }

        if (uiCallback != null) {
            uiCallback.onNoteResult(idx, scored.wasCorrect);
        }
        notifyUi();
    }

    private boolean isPitched(double probability) {
        return probability >= MIN_PROBABILITY;
    }

    private void notifyUi() {
        if (uiCallback != null && tracker != null) {
            uiCallback.onScoreUpdate(tracker.getScore(),
                    tracker.getCurrentStreak(), tracker.getMaxStreak());
        }
    }

    /** Highest attainable score for this score and difficulty. */
    public double getMaxScore() {
        return tracker == null ? 0.0 : tracker.getMaxScore();
    }

    public int getCurrentStreak() {
        return tracker == null ? 0 : tracker.getCurrentStreak();
    }

    public int getMaxStreak() {
        return tracker == null ? 0 : tracker.getMaxStreak();
    }

    private int noteFromFrequency(double frequencyHz) {
        if (frequencyHz <= 0) return -1;
        // MIDI note number from frequency: 69 = A4 = 440 Hz.
        double midi = 69.0 + 12.0 * (Math.log(frequencyHz / 440.0) / Math.log(2.0));
        return (int) Math.round(midi);
    }

    /** Cents deviation of a frequency from the nearest equal-tempered pitch. */
    public static double centsFromNearest(double frequencyHz) {
        if (frequencyHz <= 0) return 0;
        double midi = 69.0 + 12.0 * (Math.log(frequencyHz / 440.0) / Math.log(2.0));
        double nearest = Math.round(midi);
        return (midi - nearest) * 100.0;
    }

    public int getDetectedCount() {
        return acceptedCount;
    }

    @Override
    public void onSilence() {
        // Silence is expected between notes; reset the debounce so the next
        // note onset is accepted immediately.
        lastAcceptedMs = 0;
    }
}
