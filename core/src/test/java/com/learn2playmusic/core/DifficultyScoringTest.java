package com.learn2playmusic.core;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoredNote;
import com.learn2playmusic.core.scoring.ScoringEngine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DifficultyScoringTest {

    private static final Note C4 = new Note(60, 261.626, 0, 4, false, 1,
            "quarter", "C", 0, 4);

    @Test
    void easyIgnoresTiming() {
        ScoredNote result = ScoringEngine.evaluate(C4, 5000, 60, 0, 5000, Difficulty.EASY);
        assertTrue(result.wasCorrect, "Easy mode accepts the right note even when very late");
        assertTrue(result.wasTimingCorrect, "Timing is not judged in easy mode");
    }

    @Test
    void easyRejectsWrongNoteEvenWithPerfectTiming() {
        ScoredNote result = ScoringEngine.evaluate(C4, 0, 62, 200, 0, Difficulty.EASY);
        assertFalse(result.wasCorrect, "Easy mode still requires the right pitch");
    }

    @Test
    void easyAcceptsNoteWithinFiftyCents() {
        ScoredNote result = ScoringEngine.evaluate(C4, 1234, 60, 50, 9999, Difficulty.EASY);
        assertTrue(result.wasCorrect);
    }

    @Test
    void hardRejectsLateNote() {
        ScoredNote result = ScoringEngine.evaluate(C4, 5000, 60, 0, 5000, Difficulty.HARD);
        assertFalse(result.wasCorrect, "Hard mode requires the correct tempo");
        assertTrue(result.wasPitchCorrect);
    }

    @Test
    void mediumIsMoreForgivingThanHard() {
        ScoredNote hard = ScoringEngine.evaluate(C4, 400, 60, 0, 400, Difficulty.HARD);
        ScoredNote medium = ScoringEngine.evaluate(C4, 400, 60, 0, 400, Difficulty.MEDIUM);
        assertFalse(hard.wasCorrect);
        assertTrue(medium.wasCorrect);
    }
}
