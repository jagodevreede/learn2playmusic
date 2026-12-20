package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.Difficulty;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchProcessorListenerTest {

    private static final double C4_HZ = 261.626;
    private static final double D3_HZ = 146.832;
    private static final double C3_HZ = 130.813;
    private static final double D4_HZ = 293.665;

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
        Note note = new Note(60, C4_HZ, 0, 4, false, 1, "quarter", "C", 0, 4);
        Score score = new Score(4, List.of(new Measure(1, List.of(note))),
                List.of(note), 60.0, "Test", 0.0);
        return new PitchProcessorListener(score);
    }

    @Test
    void armedFirstNoteTriggersOnceAndIsScoredWithZeroTiming() {
        PitchProcessorListener listener = listenerWithOneNote();
        PlaybackClock clock = new PlaybackClock();
        clock.configure(60, 0);  // deliberately not stamped: timing would be MAX_VALUE
        listener.attachClock(clock);
        listener.setDifficulty(Difficulty.HARD);
        listener.setEnabled(true);

        AtomicInteger triggers = new AtomicInteger();
        AtomicInteger results = new AtomicInteger();
        AtomicInteger correct = new AtomicInteger();
        AtomicLong triggerTs = new AtomicLong(-1);
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                results.incrementAndGet();
                if (wasCorrect) correct.incrementAndGet();
            }

            @Override
            public void onFirstNoteDetected(double frequencyHz, double confidence,
                                            long timestampNs) {
                triggers.incrementAndGet();
                triggerTs.set(timestampNs);
            }
        });

        listener.setAwaitingFirstNote(true);
        assertTrue(listener.isAwaitingFirstNote());

        // Low confidence is breath noise, not a trigger.
        listener.onPitchDetected(C4_HZ, 0.5, 1_000_000L);
        assertEquals(0, triggers.get());

        // First confident onset triggers once the pitch is stable, is judged
        // even without a clock stamp, and is timestamped at the candidate start.
        feedStable(listener, C4_HZ, 500);
        assertEquals(1, triggers.get());
        assertEquals(500_000_000L, triggerTs.get());
        assertEquals(1, results.get());
        assertEquals(1, correct.get(), "forced zero timing must satisfy Hard mode");
        assertFalse(listener.isAwaitingFirstNote());

        // Further frames for the held note must not re-trigger or re-score it.
        listener.onPitchDetected(C4_HZ, 0.95, 600_000_000L);
        listener.onPitchDetected(C4_HZ, 0.95, 700_000_000L);
        assertEquals(1, triggers.get());
        assertEquals(1, results.get());
        assertEquals(1, listener.getDetectedCount());
    }

    @Test
    void unarmedNotesUseNormalTimingJudgement() {
        PitchProcessorListener listener = listenerWithOneNote();
        PlaybackClock clock = new PlaybackClock();
        clock.configure(60, 0);  // not stamped, so timing deviation is MAX_VALUE
        listener.attachClock(clock);
        listener.setDifficulty(Difficulty.HARD);

        AtomicInteger correct = new AtomicInteger();
        AtomicInteger results = new AtomicInteger();
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                results.incrementAndGet();
                if (wasCorrect) correct.incrementAndGet();
            }
        });

        assertFalse(listener.isAwaitingFirstNote());
        feedStable(listener, C4_HZ, 1);
        assertEquals(1, results.get(), "a stable pitch is judged once");
        assertEquals(0, correct.get(), "without an armed run the note is judged normally");
    }

    @Test
    void disabledScoringIgnoresNotesUntilNextPerformance() {
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        AtomicInteger results = new AtomicInteger();
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                results.incrementAndGet();
            }
        });

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, results.get());

        listener.setEnabled(false);
        feedStable(listener, C3_HZ, 300);
        assertEquals(1, results.get(), "a stopped exercise must not judge more notes");

        listener.setEnabled(true);
        listener.startPerformance();
        feedStable(listener, D3_HZ, 600);
        assertEquals(2, results.get(), "a new run scores again");
    }

    @Test
    void performanceCompletesAfterTheLastNote() {
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        AtomicInteger results = new AtomicInteger();
        AtomicInteger completions = new AtomicInteger();
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                results.incrementAndGet();
            }

            @Override
            public void onPerformanceComplete() {
                completions.incrementAndGet();
            }
        });

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, results.get());
        assertEquals(0, completions.get(), "not complete before the last note");

        feedStable(listener, C3_HZ, 300);
        assertEquals(2, results.get());
        assertEquals(1, completions.get(), "last note completes the exercise once");

        listener.onSilence();
        feedStable(listener, D3_HZ, 600);
        assertEquals(2, results.get(), "frames after completion are ignored");
        assertEquals(1, completions.get());

        listener.startPerformance();
        feedStable(listener, D3_HZ, 900);
        feedStable(listener, C3_HZ, 1200);
        assertEquals(4, results.get());
        assertEquals(2, completions.get(), "a new run can complete again");
    }

    @Test
    void glideFramesDoNotConsumeTheNextNote() {
        // Score: D3 then C3. Ease Easy judges pitch only.
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        AtomicInteger results = new AtomicInteger();
        AtomicInteger correct = new AtomicInteger();
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                results.incrementAndGet();
                if (wasCorrect) correct.incrementAndGet();
            }
        });

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, results.get());

        // Slide down D -> C through the frequencies YIN reports mid-glide.
        // None of these unsettled frames may be judged as the C.
        double[] glide = {141.6, 139.1, 136.3, 129.6};
        for (int i = 0; i < glide.length; i++) {
            listener.onPitchDetected(glide[i], 0.95, (200 + i * 12L) * 1_000_000L);
        }
        assertEquals(1, results.get(), "glide frames must not trigger an onset");

        // Settled C is judged once, correctly, against the C.
        feedStable(listener, C3_HZ, 260);
        assertEquals(2, results.get());
        assertEquals(2, correct.get());
    }

    @Test
    void wrongNoteResultReportsTheDetectedMidiPitch() {
        PitchProcessorListener listener = listenerWithOneNote();
        listener.setDifficulty(Difficulty.EASY);
        AtomicInteger results = new AtomicInteger();
        AtomicInteger correct = new AtomicInteger();
        AtomicInteger detectedMidi = new AtomicInteger(-1);
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect, int midiNote) {
                results.incrementAndGet();
                if (wasCorrect) correct.incrementAndGet();
                detectedMidi.set(midiNote);
            }
        });

        // Expected C4, played D4.
        feedStable(listener, D4_HZ, 0);
        assertEquals(1, results.get());
        assertEquals(0, correct.get());
        assertEquals(62, detectedMidi.get());
    }

    @Test
    void midNoteOctaveFlipIsIgnored() {
        // Score: D3 then C3, but YIN flips to D4 halfway through the held D.
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 48}, new double[]{D3_HZ, C3_HZ});
        listener.setDifficulty(Difficulty.EASY);
        AtomicInteger results = new AtomicInteger();
        AtomicInteger correct = new AtomicInteger();
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                results.incrementAndGet();
                if (wasCorrect) correct.incrementAndGet();
            }
        });

        feedStable(listener, D3_HZ, 0);
        assertEquals(1, results.get());

        // A stable octave-up pitch where C is expected: ignored, not judged.
        feedStable(listener, D4_HZ, 300);
        assertEquals(1, results.get(), "octave flip must not consume the C");
        assertEquals(1, listener.getDetectedCount());

        // The real C still scores, in sequence.
        feedStable(listener, C3_HZ, 600);
        assertEquals(2, results.get());
        assertEquals(2, correct.get());
    }

    @Test
    void genuineOctaveLeapToExpectedNoteIsAccepted() {
        // Score: D3 then D4. The octave guard must not block a leap the
        // score actually expects.
        PitchProcessorListener listener = listenerWithNotes(
                new int[]{50, 62}, new double[]{D3_HZ, D4_HZ});
        listener.setDifficulty(Difficulty.EASY);
        AtomicInteger correct = new AtomicInteger();
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                if (wasCorrect) correct.incrementAndGet();
            }
        });

        feedStable(listener, D3_HZ, 0);
        feedStable(listener, D4_HZ, 300);
        assertEquals(2, listener.getDetectedCount());
        assertEquals(2, correct.get());
    }
}
