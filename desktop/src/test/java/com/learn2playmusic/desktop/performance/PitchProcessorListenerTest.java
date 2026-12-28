package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.playback.PlaybackClock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchProcessorListenerTest {

    private static final double C4_HZ = 261.626;
    private static final double D3_HZ = 146.832;
    private static final double C3_HZ = 130.813;
    private static final double D4_HZ = 293.665;
    private static final double A3_HZ = 220.0;

    /** Collects the listener callbacks each test cares about. */
    private static final class RecordingCallback implements PitchProcessorListener.UiCallback {
        final AtomicInteger results = new AtomicInteger();
        final AtomicInteger correct = new AtomicInteger();
        final AtomicInteger completions = new AtomicInteger();
        final AtomicInteger triggers = new AtomicInteger();
        final AtomicLong triggerTs = new AtomicLong(-1);
        final AtomicInteger detectedMidi = new AtomicInteger(-1);

        @Override
        public void onScoreUpdate(double score, int streak, int maxStreak) { }

        @Override
        public void onNoteResult(int noteIndex, boolean wasCorrect, int midiNote) {
            results.incrementAndGet();
            if (wasCorrect) correct.incrementAndGet();
            detectedMidi.set(midiNote);
        }

        @Override
        public void onFirstNoteDetected(double frequencyHz, double confidence,
                                        long timestampNs) {
            triggers.incrementAndGet();
            triggerTs.set(timestampNs);
        }

        @Override
        public void onPerformanceComplete() {
            completions.incrementAndGet();
        }
    }

    /** Feed the same pitch at live-mic frame spacing until the stability gate passes. */
    private static void feedStable(PitchProcessorListener listener, double hz, long startMs) {
        for (int i = 0; i < 5; i++) {
            listener.onPitchDetected(hz, 0.95, (startMs + i * 12L) * 1_000_000L);
        }
    }

    private static PitchProcessorListener listenerWithNotes(int[] midiNotes, double[] freqs) {
        List<Note> notes = new ArrayList<>();
        for (int i = 0; i < midiNotes.length; i++) {
            notes.add(new Note(midiNotes[i], freqs[i], i * 4, 4, false, 1,
                    "quarter", "C", 0, 4));
        }
        Score score = new Score(4, List.of(new Measure(1, notes)), notes, 60.0, "Test", 0.0);
        return new PitchProcessorListener(score);
    }

    private static PitchProcessorListener listenerWithOneNote() {
        return listenerWithNotes(new int[]{60}, new double[]{C4_HZ});
    }

    @Test
    void armedFirstNoteTriggersOnceAndIsScoredWithZeroTiming() {
        PitchProcessorListener listener = listenerWithOneNote();
        PlaybackClock clock = new PlaybackClock();
        clock.configure(60, 0);  // deliberately not stamped: timing would be MAX_VALUE
        listener.attachClock(clock);
        listener.setDifficulty(Difficulty.HARD);
        listener.setEnabled(true);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        listener.setAwaitingFirstNote(true);

        // Low confidence is breath noise, not a trigger.
        listener.onPitchDetected(C4_HZ, 0.5, 1_000_000L);
        assertEquals(0, callback.triggers.get());

        // First confident onset triggers once the pitch is stable, is judged
        // even without a clock stamp, and is timestamped at the candidate start.
        feedStable(listener, C4_HZ, 500);
        assertEquals(1, callback.triggers.get());
        assertEquals(500_000_000L, callback.triggerTs.get());
        assertEquals(1, callback.results.get());
        assertEquals(1, callback.correct.get(), "forced zero timing must satisfy Hard mode");

        // Further frames for the held note must not re-trigger or re-score it.
        listener.onPitchDetected(C4_HZ, 0.95, 600_000_000L);
        listener.onPitchDetected(C4_HZ, 0.95, 700_000_000L);
        assertEquals(1, callback.triggers.get());
        assertEquals(1, callback.results.get());
    }

    @Test
    void unarmedNotesUseNormalTimingJudgement() {
        PitchProcessorListener listener = listenerWithOneNote();
        PlaybackClock clock = new PlaybackClock();
        clock.configure(60, 0);  // not stamped, so timing deviation is MAX_VALUE
        listener.attachClock(clock);
        listener.setDifficulty(Difficulty.HARD);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, C4_HZ, 1);
        assertEquals(1, callback.results.get(), "a stable pitch is judged once");
        assertEquals(0, callback.correct.get(), "without an armed run the note is judged normally");
    }

    @Test
    void disabledScoringIgnoresNotesUntilNextPerformance() {
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, callback.results.get());

        listener.setEnabled(false);
        feedStable(listener, C3_HZ, 300);
        assertEquals(1, callback.results.get(), "a stopped exercise must not judge more notes");

        listener.setEnabled(true);
        listener.startPerformance();
        feedStable(listener, D3_HZ, 600);
        assertEquals(2, callback.results.get(), "a new run scores again");
    }

    @Test
    void performanceCompletesAfterTheLastNoteIsReleased() {
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, callback.results.get());
        assertEquals(0, callback.completions.get(), "not complete before the last note");

        feedStable(listener, C3_HZ, 300);
        assertEquals(2, callback.results.get());
        assertEquals(0, callback.completions.get(),
                "completion waits for the final note's release so its duration is known");

        listener.onPitchReleased(525_000_000L);
        assertEquals(1, callback.completions.get(), "release completes the exercise once");
        PerformanceReport report = listener.getReport();
        assertEquals(2, report.notes().size());
        assertEquals(300, report.notes().get(0).playedDurationMs(), "legato C ended the D note");
        assertEquals(225, report.notes().get(1).playedDurationMs(), "final C held 225 ms");

        listener.onSilence();
        feedStable(listener, D3_HZ, 600);
        assertEquals(2, callback.results.get(), "frames after completion are ignored");
        assertEquals(1, callback.completions.get());

        listener.startPerformance();
        feedStable(listener, D3_HZ, 900);
        feedStable(listener, C3_HZ, 1200);
        assertEquals(4, callback.results.get());
        assertEquals(1, callback.completions.get(), "the new run still awaits its final release");
        listener.onPitchReleased(1_400_000_000L);
        assertEquals(2, callback.completions.get(), "a new run can complete again");
    }

    @Test
    void reportRecordsPitchErrorsTimingAndNoteDurations() {
        // Score: D3 then C3, quarter notes at 120 BPM (500 ms per note).
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        PlaybackClock clock = new PlaybackClock();
        clock.configure(120.0, 0);
        clock.markBeatOneIfUnset(0L);
        listener.attachClock(clock);
        listener.setTempoBpm(120.0);
        listener.setDifficulty(Difficulty.HARD);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);          // correct, on time
        feedStable(listener, A3_HZ, 600);        // wrong pitch, 100 ms late
        listener.onPitchReleased(900_000_000L);  // held 300 ms

        PerformanceReport report = listener.getReport();
        assertEquals(1, report.goodNoteCount());
        assertEquals(1, report.wrongNoteCount());
        assertEquals(1, report.pitchErrorCount());
        assertEquals(0, report.timingErrorCount(), "100 ms late is within Hard's 150 ms max");
        assertEquals(500, report.notes().get(0).expectedDurationMs());
        assertEquals(600, report.notes().get(0).playedDurationMs());
        assertEquals(900, report.totalPlayedMs());

        PerformanceReport.NoteResult wrong = report.notes().get(1);
        assertFalse(wrong.correct());
        assertFalse(wrong.pitchCorrect());
        assertTrue(wrong.timingJudged());
        assertTrue(wrong.timingCorrect());
        assertEquals(100, wrong.timingMsDeviation());
        assertEquals(300, wrong.playedDurationMs());
        assertTrue(report.detailsText().contains("WRONG PITCH"));
        assertTrue(report.detailsText().contains("expected 500 ms, played 600 ms"));
        assertTrue(report.detailsText().contains("Good notes: 1"));
        assertTrue(report.detailsText().contains("Wrong notes: 1"));
    }

    @Test
    void elapsedTimeStartsAtFirstOnsetAndFreezesAtFinalRelease() {
        PitchProcessorListener listener = listenerWithOneNote();
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        assertEquals(0L, listener.getElapsedPlayedMs(2_000_000_000L),
                "no bonus timer before the first note");
        feedStable(listener, C4_HZ, 1000);  // onset timestamp = 1000 ms
        assertEquals(250L, listener.getElapsedPlayedMs(1_250_000_000L));
        listener.onPitchReleased(1_500_000_000L);
        assertEquals(500L, listener.getElapsedPlayedMs(9_000_000_000L),
                "time is frozen after the final note's release");
    }

    @Test
    void easyReportMeasuresDurationButDoesNotJudgeTiming() {
        PitchProcessorListener listener = listenerWithOneNote();
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, C4_HZ, 0);
        listener.onPitchReleased(250_000_000L);

        PerformanceReport report = listener.getReport();
        assertEquals(1, report.goodNoteCount());
        assertEquals(0, report.timingErrorCount());
        assertFalse(report.notes().get(0).timingJudged());
        assertEquals(250, report.notes().get(0).playedDurationMs());
        assertTrue(report.detailsText().contains("not judged (Easy"));
    }

    @Test
    void reportUsesTitleTempoAndMeasure() {
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setTitle("Sight reading");
        listener.setTempoBpm(60.0);
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);
        feedStable(listener, D3_HZ, 0);
        feedStable(listener, C3_HZ, 500);
        listener.onPitchReleased(800_000_000L);

        PerformanceReport report = listener.getReport();
        assertEquals("Sight reading", report.title());
        assertEquals(60.0, report.tempoBpm());
        assertEquals(1, report.notes().get(0).measureNumber());
        assertEquals(1000, report.notes().get(0).expectedDurationMs());
        assertTrue(report.detailsText().contains("Sight reading"));
    }

    @Test
    void stopPerformanceClosesHeldNoteAndReturnsPartialReport() {
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, callback.results.get());
        assertEquals(0, callback.completions.get(), "manual stop is not a completion callback");

        PerformanceReport report = listener.stopPerformance(400_000_000L);
        assertEquals(1, report.notes().size());
        assertEquals(400, report.notes().get(0).playedDurationMs(),
                "a note still held at Stop ends at the stop time");
        assertEquals(400, report.totalPlayedMs());

        feedStable(listener, C3_HZ, 500);
        assertEquals(1, callback.results.get(), "frames after Stop are ignored");
        assertEquals(1, listener.getReport().notes().size());
        assertEquals(0, callback.completions.get());
    }

    @Test
    void glideFramesDoNotConsumeTheNextNote() {
        // Score: D3 then C3. Easy judges pitch only.
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, callback.results.get());

        // Slide down D -> C through the frequencies YIN reports mid-glide.
        // None of these unsettled frames may be judged as the C.
        double[] glide = {141.6, 139.1, 136.3, 129.6};
        for (int i = 0; i < glide.length; i++) {
            listener.onPitchDetected(glide[i], 0.95, (200 + i * 12L) * 1_000_000L);
        }
        assertEquals(1, callback.results.get(), "glide frames must not trigger an onset");

        // Settled C is judged once, correctly, against the C.
        feedStable(listener, C3_HZ, 260);
        assertEquals(2, callback.results.get());
        assertEquals(2, callback.correct.get());
    }

    @Test
    void wrongNoteResultReportsTheDetectedMidiPitch() {
        PitchProcessorListener listener = listenerWithOneNote();
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        // Expected C4, played D4.
        feedStable(listener, D4_HZ, 0);
        assertEquals(1, callback.results.get());
        assertEquals(0, callback.correct.get());
        assertEquals(62, callback.detectedMidi.get());
    }

    @Test
    void midNoteOctaveFlipIsIgnored() {
        // Score: D3 then C3, but YIN flips to D4 halfway through the held D.
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, callback.results.get());

        // A stable octave-up pitch where C is expected: ignored, not judged.
        feedStable(listener, D4_HZ, 300);
        assertEquals(1, callback.results.get(), "octave flip must not consume the C");

        // The real C still scores, in sequence.
        feedStable(listener, C3_HZ, 600);
        assertEquals(2, callback.results.get());
        assertEquals(2, callback.correct.get());
    }

    @Test
    void genuineOctaveLeapToExpectedNoteIsAccepted() {
        // Score: D3 then D4. The octave guard must not block a leap the
        // score actually expects.
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 62}, new double[]{D3_HZ, D4_HZ});
        listener.setDifficulty(Difficulty.EASY);
        RecordingCallback callback = new RecordingCallback();
        listener.setUiCallback(callback);

        feedStable(listener, D3_HZ, 0);
        feedStable(listener, D4_HZ, 300);
        assertEquals(2, callback.results.get());
        assertEquals(2, callback.correct.get());
    }
}
