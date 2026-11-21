package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.Difficulty;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchProcessorListenerTest {

    private static final double C4_HZ = 261.626;

    private static PitchProcessorListener listenerWithOneNote() {
        Note note = new Note(60, C4_HZ, 0, 4, false, 1, "quarter", "C", 0, 4);
        Score score = new Score(4, List.of(new Measure(1, List.of(note))),
                List.of(note), 60.0, "Test");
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
            }
        });

        listener.setAwaitingFirstNote(true);
        assertTrue(listener.isAwaitingFirstNote());

        // Low confidence is breath noise, not a trigger.
        listener.onPitchDetected(C4_HZ, 0.5, 1_000_000L);
        assertEquals(0, triggers.get());

        // First confident onset triggers and is judged even without a clock stamp.
        listener.onPitchDetected(C4_HZ, 0.95, 500_000_000L);
        assertEquals(1, triggers.get());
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
        listener.setUiCallback(new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double score, int streak, int maxStreak) { }

            @Override
            public void onNoteResult(int noteIndex, boolean wasCorrect) {
                if (wasCorrect) correct.incrementAndGet();
            }
        });

        assertFalse(listener.isAwaitingFirstNote());
        listener.onPitchDetected(C4_HZ, 0.95, 1_000_000L);
        assertEquals(0, correct.get(), "without an armed run the note is judged normally");
    }
}
