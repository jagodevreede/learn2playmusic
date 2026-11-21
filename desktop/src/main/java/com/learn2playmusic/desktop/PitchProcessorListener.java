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
 * Listener that turns mic pitch detections into scored notes.
 * <p>
 * Only genuine note onsets are judged: a held note produces one result, and a
 * silence (via {@link MicInput#stop()} / {@link #onSilence()}) is required before
 * the same pitch can trigger again. Rests are skipped — they demand silence and
 * are not judged. All timing comes from the shared {@link PlaybackClock}, so the
 * count-in and manual tempo apply here as well as to the visual play-through.
 */
public class PitchProcessorListener implements MicInput.PitchListener {

    /** Callback so the UI can show live score + streak. */
    public interface UiCallback {
        void onScoreUpdate(double score, int streak, int maxStreak);

        /** Fired for every detected note so the sheet can show green/red feedback. */
        default void onNoteResult(int noteIndex, boolean correct) { }

        /** Fired when a new performance starts so old note colors can be cleared. */
        default void onPerformanceReset() { }

        /**
         * Fired once, on the mic thread, when the first confident note of an
         * armed first-note run is detected. The stamp shares the monotonic
         * clock used by {@link PlaybackClock}.
         */
        default void onFirstNoteDetected(double frequencyHz, double confidence, long timestampNs) { }
    }

    /** Minimum probability to accept a pitch reading (0..1). */
    private static final double MIN_PROBABILITY = 0.70;

    /** Minimum gap between accepted note onsets (ns) — avoids re-triggering on a held note. */
    private static final long MIN_ONSET_GAP_NS = 90_000_000L;

    /** A change of at least this many cents counts as a new note even without silence. */
    private static final double PITCH_CHANGE_CENTS = 60.0;

    private final List<Note> expectedNotes = new ArrayList<>();
    private final int divisions;
    private final AtomicInteger noteIndex = new AtomicInteger(0);

    private volatile PlaybackClock clock;
    private volatile long lastAcceptedNs = 0;
    private volatile boolean hasAccepted = false;
    private volatile double lastFrequencyHz = 0;
    private volatile boolean noteActive = false;
    private volatile int acceptedCount = 0;

    private volatile ScoreTracker tracker;
    private UiCallback uiCallback;
    /** While the tuner screen is active the practice scorer must ignore mic frames. */
    private volatile boolean enabled = true;
    /** Selected judging rules; easy (pitch only) is the default. */
    private volatile Difficulty difficulty = Difficulty.EASY;
    /** First-note start: watch for one onset, but don't score until it triggers the run. */
    private volatile boolean awaitingFirstNote = false;

    public PitchProcessorListener(Score score) {
        this.divisions = score.getDivisions();
        for (Note note : score.getNotes()) {
            // Rests require silence; they are advanced past, never judged.
            if (!note.isRest) {
                expectedNotes.add(note);
            }
        }
        startPerformance();
    }

    public void setUiCallback(UiCallback cb) {
        this.uiCallback = cb;
    }

    /** Use the metronome's clock as the single timing reference for this run. */
    public void attachClock(PlaybackClock clock) {
        this.clock = clock;
    }

    /** Enable/disable scoring (used when switching to the tuner screen). */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            noteActive = false;
        }
    }

    /** Arm first-note start; the next confident onset triggers the run. */
    public void setAwaitingFirstNote(boolean awaiting) {
        this.awaitingFirstNote = awaiting;
        if (awaiting) {
            noteActive = false;
        }
    }

    public boolean isAwaitingFirstNote() {
        return awaitingFirstNote;
    }

    /** Choose how strictly a performance is judged (also resets the score). */
    public void setDifficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        startPerformance();
    }

    /** Reset the judgement state for a new performance. */
    public void startPerformance() {
        this.lastAcceptedNs = 0;
        this.hasAccepted = false;
        this.lastFrequencyHz = 0;
        this.noteActive = false;
        this.acceptedCount = 0;
        this.noteIndex.set(0);
        this.tracker = new ScoreTracker(expectedNotes.size(), difficulty);
        if (uiCallback != null) {
            uiCallback.onPerformanceReset();
        }
        notifyUi();
    }

    @Override
    public void onPitchDetected(double frequencyHz, double confidence, long timestampNs) {
        if (!enabled) return;

        // Ignore unpitched / low-confidence frames (breath noise, silence).
        // Treat them as a release so the same note can be played again.
        if (!isPitched(confidence) || frequencyHz <= 0) {
            noteActive = false;
            return;
        }

        // Onset detection: either the player released between notes, or the
        // pitch moved far enough to be a new note (slurred/legato passage).
        boolean newOnset = !noteActive;
        if (!newOnset && lastFrequencyHz > 0) {
            double cents = 1200.0 * Math.log(frequencyHz / lastFrequencyHz) / Math.log(2.0);
            newOnset = Math.abs(cents) >= PITCH_CHANGE_CENTS;
        }
        if (!newOnset) return;

        // Debounce every accepted onset, correct or not — otherwise holding a
        // wrong note would burn through the whole score in milliseconds.
        if (hasAccepted && (timestampNs - lastAcceptedNs) < MIN_ONSET_GAP_NS) {
            return;
        }

        if (awaitingFirstNote) {
            // Flip first so a second YIN frame for the same note cannot re-trigger.
            awaitingFirstNote = false;
            if (uiCallback != null) {
                uiCallback.onFirstNoteDetected(frequencyHz, confidence, timestampNs);
            }
            // The callback stamps the clock before we get here. Force zero
            // timing deviation so detection latency never penalises this note.
            acceptOnset(frequencyHz, timestampNs, true);
            return;
        }

        acceptOnset(frequencyHz, timestampNs, false);
    }

    /** Judge one accepted onset against the next expected note. */
    private void acceptOnset(double frequencyHz, long timestampNs, boolean forceZeroTiming) {
        int idx = noteIndex.get();
        if (idx >= expectedNotes.size()) {
            return;
        }

        Note expected = expectedNotes.get(idx);
        int midiNote = noteFromFrequency(frequencyHz);
        int expectedMidi = expected.midiNote;

        // Timing comes from the shared clock (includes count-in + manual tempo).
        PlaybackClock activeClock = clock;
        int timingMsDeviation = forceZeroTiming ? 0 : (activeClock != null
                ? activeClock.deviationMs(timestampNs, expected.startTick, divisions)
                : Integer.MAX_VALUE);
        int detectedMs = activeClock != null ? (int) activeClock.elapsedMs(timestampNs) : 0;

        // Fine-grained intonation relative to the expected sounding frequency,
        // instead of a semitone-quantised cents value.
        int pitchCentsDeviation;
        if (expected.frequency > 0) {
            pitchCentsDeviation = (int) Math.round(
                    1200.0 * Math.log(frequencyHz / expected.frequency) / Math.log(2.0));
        } else if (expectedMidi >= 0 && midiNote >= 0) {
            pitchCentsDeviation = (midiNote - expectedMidi) * 100;
        } else {
            pitchCentsDeviation = Integer.MAX_VALUE;
        }

        ScoredNote scored = ScoringEngine.evaluate(expected, detectedMs, midiNote,
                pitchCentsDeviation, timingMsDeviation, difficulty);

        tracker.add(scored);
        acceptedCount++;
        lastAcceptedNs = timestampNs;
        hasAccepted = true;
        lastFrequencyHz = frequencyHz;
        noteActive = true;
        noteIndex.incrementAndGet();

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
        // A real release: the next onset can be accepted immediately, even if
        // two fast consecutive notes are closer than the debounce window.
        noteActive = false;
        hasAccepted = false;
    }
}
