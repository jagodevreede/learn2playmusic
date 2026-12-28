package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.music.PitchMath;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoreTracker;
import com.learn2playmusic.core.scoring.ScoredNote;
import com.learn2playmusic.core.scoring.ScoringEngine;
import com.learn2playmusic.desktop.audio.MicInput;
import com.learn2playmusic.desktop.playback.PlaybackClock;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Listener that turns mic pitch detections into scored notes.
 * <p>
 * Only genuine note onsets are judged: a held note produces one result, and a
 * silence (via {@link MicInput#stop()} / {@link #onSilence()}) is required before
 * the same pitch can trigger again. Rests are skipped — they demand silence and
 * are not judged. All timing comes from the shared {@link PlaybackClock}, so the
 * count-in and manual tempo apply here as well as to the visual play-through.
 * <p>
 * An onset is only judged once the pitch has held roughly steady for
 * {@link #STABILITY_WINDOW_NS}: YIN frames heard while sliding between notes
 * (legato/glissando) must not consume the next expected note. A stable pitch
 * exactly an octave away from the last accepted note is also ignored (YIN
 * frequently flips to the octave mid-note when the fundamental is weak),
 * unless that octave pitch is the next expected note.
 * <p>
 * Completion waits for the final note to end (release/silence or a following
 * onset) so its held duration can be reported. The resulting
 * {@link PerformanceReport} records per-note durations, pitch/timing errors and
 * the reason each note was or was not accepted.
 */
public class PitchProcessorListener implements MicInput.PitchListener {

    /** Callback so the UI can show live score + streak. */
    public interface UiCallback {
        void onScoreUpdate(double score, int streak, int maxStreak);

        /**
         * Fired for every detected note with the detected concert MIDI pitch,
         * so the sheet can place the played note when the expected one is wrong.
         */
        void onNoteResult(int noteIndex, boolean correct, int detectedMidiNote);

        /** Fired when a new performance starts so old note colors can be cleared. */
        default void onPerformanceReset() { }

        /** Fired once, on the mic thread, after the last expected note has ended. */
        default void onPerformanceComplete() { }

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

    /** How long a candidate pitch must hold steady before it is judged as an onset. */
    private static final long STABILITY_WINDOW_NS = 35_000_000L;

    /** Candidate frames further than this from the candidate's first frame restart the window. */
    private static final double STABILITY_TOLERANCE_CENTS = 50.0;

    /** A gap between pitched frames larger than this abandons the current candidate. */
    private static final long MAX_CANDIDATE_GAP_NS = 100_000_000L;

    /** One accepted note while its held duration is still being tracked. */
    private static final class PendingNote {
        final int noteNumber;
        final int measureNumber;
        final int expectedMidi;
        final int detectedMidi;
        final double expectedFrequencyHz;
        final double detectedFrequencyHz;
        final int pitchCentsDeviation;
        final int timingMsDeviation;
        final int detectedAtMs;
        final int expectedDurationMs;
        final boolean correct;
        final boolean pitchCorrect;
        final boolean timingCorrect;
        final boolean timingJudged;
        final double quality;
        final long onsetNs;
        long releaseNs = -1L;

        PendingNote(int noteNumber, int measureNumber, Note expected,
                    double detectedFrequencyHz, int detectedMidi,
                    int pitchCentsDeviation, int timingMsDeviation, int detectedAtMs,
                    int expectedDurationMs, boolean timingJudged, ScoredNote scored,
                    long onsetNs) {
            this.noteNumber = noteNumber;
            this.measureNumber = measureNumber;
            this.expectedMidi = expected.midiNote;
            this.detectedMidi = detectedMidi;
            this.expectedFrequencyHz = expected.frequency;
            this.detectedFrequencyHz = detectedFrequencyHz;
            this.pitchCentsDeviation = pitchCentsDeviation;
            this.timingMsDeviation = timingMsDeviation;
            this.detectedAtMs = detectedAtMs;
            this.expectedDurationMs = expectedDurationMs;
            this.correct = scored.wasCorrect;
            this.pitchCorrect = scored.wasPitchCorrect;
            this.timingCorrect = scored.wasTimingCorrect;
            this.timingJudged = timingJudged;
            this.quality = scored.quality;
            this.onsetNs = onsetNs;
        }

        PerformanceReport.NoteResult toResult() {
            long playedNs = releaseNs >= onsetNs ? releaseNs - onsetNs : 0L;
            int playedMs = (int) Math.max(0L, Math.round(playedNs / 1_000_000.0));
            return new PerformanceReport.NoteResult(
                    noteNumber, measureNumber, expectedMidi, detectedMidi,
                    expectedFrequencyHz, detectedFrequencyHz,
                    pitchCentsDeviation, timingMsDeviation, detectedAtMs,
                    expectedDurationMs, playedMs,
                    correct, pitchCorrect, timingCorrect, timingJudged, quality);
        }
    }

    private final List<Note> expectedNotes = new ArrayList<>();
    private final Map<Note, Integer> measureByNote = new IdentityHashMap<>();
    private final int divisions;
    private final double transposeSemitones;
    private final AtomicInteger noteIndex = new AtomicInteger(0);
    private final List<PendingNote> pendingNotes = new ArrayList<>();

    private volatile PlaybackClock clock;
    private volatile long lastAcceptedNs = 0;
    private volatile boolean hasAccepted = false;
    private volatile double lastFrequencyHz = 0;
    private volatile boolean noteActive = false;

    // Stability-gate candidate: a possible onset whose pitch has not yet held
    // steady long enough to be judged. Guarded by `synchronized` on the
    // listener methods (mic thread vs UI thread resets).
    private long candidateStartNs = 0;
    private long candidateLastNs = 0;
    private double candidateAnchorHz = 0;
    private final List<Double> candidateFrequencies = new ArrayList<>();

    private volatile ScoreTracker tracker;
    private UiCallback uiCallback;
    /** While the tuner screen is active the practice scorer must ignore mic frames. */
    private volatile boolean enabled = true;
    /** Selected judging rules; easy (pitch only) is the default. */
    private volatile Difficulty difficulty = Difficulty.EASY;
    /** First-note start: watch for one onset, but don't score until it triggers the run. */
    private volatile boolean awaitingFirstNote = false;
    /** True after the final expected note has been judged; further notes are not scored. */
    private boolean allNotesJudged = false;
    /** True once the final note's release has been observed; later frames are ignored. */
    private boolean completed = false;
    private String title;
    private volatile double tempoBpm;
    private long lastPitchTimestampNs = 0;
    private long firstOnsetNs = -1L;
    private long lastReleaseNs = -1L;

    public PitchProcessorListener(Score score) {
        this.divisions = score.getDivisions();
        this.title = score.getTitle();
        this.tempoBpm = score.getTempoBpm();
        this.transposeSemitones = score.getTransposeSemitones();
        for (int i = 0; i < score.getMeasures().size(); i++) {
            for (Note note : score.getMeasures().get(i).getNotes()) {
                measureByNote.put(note, i + 1);
            }
        }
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

    /** Title shown in the completion report (may be a filename fallback). */
    public void setTitle(String title) {
        if (title != null && !title.isBlank()) this.title = title;
    }

    /** Effective session tempo used to report expected note lengths. */
    public void setTempoBpm(double tempoBpm) {
        if (Double.isFinite(tempoBpm) && tempoBpm > 0) this.tempoBpm = tempoBpm;
    }

    /** Enable/disable scoring (used when switching to the tuner screen). */
    public synchronized void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            noteActive = false;
            clearCandidate();
        }
    }

    /** Arm first-note start; the next confident onset triggers the run. */
    public synchronized void setAwaitingFirstNote(boolean awaiting) {
        this.awaitingFirstNote = awaiting;
        if (awaiting) {
            noteActive = false;
            clearCandidate();
        }
    }

    /** Choose how strictly a performance is judged (also resets the score). */
    public void setDifficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        startPerformance();
    }

    /** Reset the judgement state for a new performance. */
    public synchronized void startPerformance() {
        this.lastAcceptedNs = 0;
        this.hasAccepted = false;
        this.lastFrequencyHz = 0;
        this.noteActive = false;
        clearCandidate();
        this.completed = false;
        this.allNotesJudged = false;
        this.noteIndex.set(0);
        this.pendingNotes.clear();
        this.lastPitchTimestampNs = 0L;
        this.firstOnsetNs = -1L;
        this.lastReleaseNs = -1L;
        this.tracker = new ScoreTracker(expectedNotes.size(), difficulty);
        if (uiCallback != null) {
            uiCallback.onPerformanceReset();
        }
        notifyUi();
    }

    @Override
    public synchronized void onPitchDetected(double frequencyHz, double confidence, long timestampNs) {
        if (!enabled || completed) return;
        if (timestampNs > lastPitchTimestampNs) lastPitchTimestampNs = timestampNs;

        // Ignore unpitched / low-confidence frames (breath noise, silence).
        // Treat them as a release so the same note can be played again.
        if (!isPitched(confidence) || frequencyHz <= 0) {
            noteActive = false;
            clearCandidate();
            return;
        }

        // Onset detection: either the player released between notes, or the
        // pitch moved far enough to be a new note (slurred/legato passage).
        boolean potentialOnset = !noteActive;
        if (!potentialOnset && lastFrequencyHz > 0) {
            potentialOnset = Math.abs(PitchMath.centsBetween(frequencyHz, lastFrequencyHz))
                    >= PITCH_CHANGE_CENTS;
        }
        if (!potentialOnset) {
            clearCandidate();
            return;
        }

        // Stability gate: collect frames while the pitch stays near the
        // candidate's first frame. Sliding between notes keeps restarting
        // the window, so only a settled pitch is ever judged — and it is
        // judged at its median frequency, timestamped when it first appeared.
        boolean candidateLive = candidateAnchorHz > 0
                && timestampNs >= candidateStartNs
                && (timestampNs - candidateLastNs) <= MAX_CANDIDATE_GAP_NS;
        if (!candidateLive
                || Math.abs(PitchMath.centsBetween(frequencyHz, candidateAnchorHz))
                        > STABILITY_TOLERANCE_CENTS) {
            startCandidate(frequencyHz, timestampNs);
            return;
        }
        candidateFrequencies.add(frequencyHz);
        candidateLastNs = timestampNs;
        if (candidateFrequencies.size() < 2
                || (timestampNs - candidateStartNs) < STABILITY_WINDOW_NS) {
            return;
        }

        double medianHz = median(candidateFrequencies);
        long onsetNs = candidateStartNs;
        clearCandidate();

        // Octave guard: YIN often flips to the octave mid-note when the
        // fundamental is weak. Such a jump from the last accepted note is
        // not a new onset — unless the octave pitch is the next expected
        // note (a genuine octave leap in the score). While holding the final
        // note an octave flip must not cut that note's duration short.
        boolean octaveJump = hasAccepted && lastFrequencyHz > 0
                && isOctaveJump(medianHz, lastFrequencyHz);
        if (octaveJump) {
            if (allNotesJudged || !matchesExpected(medianHz)) return;
        }

        // Debounce every accepted onset, correct or not — otherwise holding a
        // wrong note would burn through the whole score in milliseconds.
        // Compared onset-to-onset, so a too-fast candidate is dropped but a
        // following stable candidate can still be accepted.
        if (hasAccepted && (onsetNs - lastAcceptedNs) < MIN_ONSET_GAP_NS) {
            return;
        }

        if (allNotesJudged) {
            // A legato move after the last expected note ends that note; no
            // extra notes are scored.
            finishActiveAt(onsetNs);
            completePerformance();
            return;
        }

        if (awaitingFirstNote) {
            // Flip first so a second YIN frame for the same note cannot re-trigger.
            awaitingFirstNote = false;
            if (uiCallback != null) {
                uiCallback.onFirstNoteDetected(medianHz, confidence, onsetNs);
            }
            // The callback stamps the clock before we get here. Force zero
            // timing deviation so detection latency never penalises this note.
            acceptOnset(medianHz, onsetNs, true);
            return;
        }

        acceptOnset(medianHz, onsetNs, false);
    }

    private void startCandidate(double frequencyHz, long timestampNs) {
        candidateAnchorHz = frequencyHz;
        candidateStartNs = timestampNs;
        candidateLastNs = timestampNs;
        candidateFrequencies.clear();
        candidateFrequencies.add(frequencyHz);
    }

    private void clearCandidate() {
        candidateAnchorHz = 0;
        candidateStartNs = 0;
        candidateLastNs = 0;
        candidateFrequencies.clear();
    }

    /** True when {@code frequencyHz} sits ~an octave from {@code referenceHz}. */
    private static boolean isOctaveJump(double frequencyHz, double referenceHz) {
        return Math.abs(Math.abs(PitchMath.centsBetween(frequencyHz, referenceHz)) - 1200.0)
                <= STABILITY_TOLERANCE_CENTS;
    }

    /** True when {@code frequencyHz} matches the next expected note's pitch. */
    private boolean matchesExpected(double frequencyHz) {
        int idx = noteIndex.get();
        if (idx < 0 || idx >= expectedNotes.size()) return false;
        Note expected = expectedNotes.get(idx);
        if (expected.frequency > 0) {
            return Math.abs(PitchMath.centsBetween(frequencyHz, expected.frequency))
                    <= STABILITY_TOLERANCE_CENTS;
        }
        return expected.midiNote >= 0
                && PitchMath.frequencyToNearestMidi(frequencyHz) == expected.midiNote;
    }

    private static double median(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        sorted.sort(Double::compareTo);
        int mid = sorted.size() / 2;
        return sorted.size() % 2 == 1
                ? sorted.get(mid)
                : 0.5 * (sorted.get(mid - 1) + sorted.get(mid));
    }

    /** Judge one accepted onset against the next expected note. */
    private void acceptOnset(double frequencyHz, long timestampNs, boolean forceZeroTiming) {
        int idx = noteIndex.get();
        if (idx >= expectedNotes.size()) {
            return;
        }

        // A new accepted note ends the previous held note.
        finishActiveAt(timestampNs);

        Note expected = expectedNotes.get(idx);
        int midiNote = PitchMath.frequencyToNearestMidi(frequencyHz);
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
                    PitchMath.centsBetween(frequencyHz, expected.frequency));
        } else if (expectedMidi >= 0 && midiNote >= 0) {
            pitchCentsDeviation = (midiNote - expectedMidi) * 100;
        } else {
            pitchCentsDeviation = Integer.MAX_VALUE;
        }

        ScoredNote scored = ScoringEngine.evaluate(expected, detectedMs, midiNote,
                pitchCentsDeviation, timingMsDeviation, difficulty);
        boolean timingJudged = difficulty != Difficulty.EASY && !forceZeroTiming;
        int expectedDurationMs = expectedDurationMs(expected);
        int measureNumber = measureByNote.getOrDefault(expected, 0);
        PendingNote pending = new PendingNote(
                idx + 1, measureNumber, expected, frequencyHz, midiNote,
                pitchCentsDeviation, timingMsDeviation, detectedMs,
                expectedDurationMs, timingJudged, scored, timestampNs);
        pendingNotes.add(pending);
        if (firstOnsetNs < 0) firstOnsetNs = timestampNs;

        tracker.add(scored);
        lastAcceptedNs = timestampNs;
        hasAccepted = true;
        lastFrequencyHz = frequencyHz;
        noteActive = true;
        int nextIndex = noteIndex.incrementAndGet();
        if (nextIndex >= expectedNotes.size()) {
            allNotesJudged = true;
        }

        if (uiCallback != null) {
            uiCallback.onNoteResult(idx, scored.wasCorrect, midiNote);
        }
        notifyUi();
        // Completion is reported after the final note ends, so its duration
        // is known (see onPitchReleased / onSilence).
    }

    private int expectedDurationMs(Note expected) {
        double tempo = tempoBpm > 0 ? tempoBpm : 60.0;
        if (divisions <= 0) return 0;
        double ms = expected.durationTicks * 60_000.0 / (tempo * divisions);
        if (!Double.isFinite(ms)) return 0;
        return (int) Math.max(0L, Math.round(ms));
    }

    /** Close the currently held note at the given timestamp (idempotent). */
    private void finishActiveAt(long timestampNs) {
        if (pendingNotes.isEmpty()) return;
        PendingNote active = pendingNotes.get(pendingNotes.size() - 1);
        if (active.releaseNs >= 0) return;
        long release = Math.max(active.onsetNs, timestampNs);
        active.releaseNs = release;
        if (release > lastReleaseNs) lastReleaseNs = release;
    }

    private void completePerformance() {
        if (completed || !allNotesJudged) return;
        // If the caller had no precise release timestamp (e.g. direct test
        // silence callback), fall back to the last pitch frame we saw.
        if (!pendingNotes.isEmpty()) {
            PendingNote active = pendingNotes.get(pendingNotes.size() - 1);
            if (active.releaseNs < 0) {
                long fallback = Math.max(active.onsetNs, lastPitchTimestampNs);
                finishActiveAt(fallback);
            }
        }
        completed = true;
        if (uiCallback != null) {
            uiCallback.onPerformanceComplete();
        }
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

    /** Running score points for this performance. */
    public synchronized double getScore() {
        return tracker == null ? 0.0 : tracker.getScore();
    }

    /** Highest attainable score for this score and difficulty. */
    public synchronized double getMaxScore() {
        return tracker == null ? 0.0 : tracker.getMaxScore();
    }

    /**
     * Live elapsed playing time from the first accepted onset to now (or to
     * the final release once the performance completed). 0 before the first note.
     */
    public synchronized long getElapsedPlayedMs(long nowNs) {
        if (firstOnsetNs < 0L) return 0L;
        long endNs = (completed && lastReleaseNs >= firstOnsetNs)
                ? lastReleaseNs : Math.max(firstOnsetNs, nowNs);
        return Math.max(0L, Math.round((endNs - firstOnsetNs) / 1_000_000.0));
    }

    /**
     * End the current performance immediately (manual stop) and return its
     * report. Any still-held note is closed at {@code timestampNs}, and later
     * pitch frames are ignored until the next {@link #startPerformance()}.
     */
    public synchronized PerformanceReport stopPerformance(long timestampNs) {
        finishActiveAt(timestampNs);
        noteActive = false;
        hasAccepted = false;
        clearCandidate();
        completed = true;
        return getReport();
    }

    /** Immutable report of everything judged so far. */
    public synchronized PerformanceReport getReport() {
        List<PerformanceReport.NoteResult> results = new ArrayList<>(pendingNotes.size());
        long durationSum = 0L;
        for (PendingNote pending : pendingNotes) {
            results.add(pending.toResult());
            if (pending.releaseNs >= pending.onsetNs) {
                durationSum += pending.releaseNs - pending.onsetNs;
            }
        }
        long totalMs;
        if (firstOnsetNs >= 0 && lastReleaseNs >= firstOnsetNs) {
            totalMs = Math.round((lastReleaseNs - firstOnsetNs) / 1_000_000.0);
        } else {
            totalMs = Math.round(durationSum / 1_000_000.0);
        }
        double score = tracker == null ? 0.0 : tracker.getScore();
        double maxScore = tracker == null ? 0.0 : tracker.getMaxScore();
        int bestStreak = tracker == null ? 0 : tracker.getMaxStreak();
        return new PerformanceReport(title, difficulty, transposeSemitones, tempoBpm,
                score, maxScore, bestStreak, totalMs, results);
    }

    /**
     * Mic callback when the current pitched sound ended (unpitched frames or
     * below cutoff). Closes the held note's measured duration.
     */
    @Override
    public synchronized void onPitchReleased(long timestampNs) {
        if (!enabled) return;
        if (!pendingNotes.isEmpty()) {
            PendingNote active = pendingNotes.get(pendingNotes.size() - 1);
            if (active.releaseNs < 0) finishActiveAt(timestampNs);
        }
        noteActive = false;
        if (allNotesJudged) completePerformance();
    }

    @Override
    public synchronized void onSilence() {
        if (enabled && noteActive) {
            finishActiveAt(lastPitchTimestampNs);
        }
        // A real release: the next onset can be accepted immediately, even if
        // two fast consecutive notes are closer than the debounce window.
        noteActive = false;
        hasAccepted = false;
        clearCandidate();
        if (enabled && allNotesJudged) completePerformance();
    }
}
