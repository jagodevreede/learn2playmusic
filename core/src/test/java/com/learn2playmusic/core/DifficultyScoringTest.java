package com.learn2playmusic.core;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoreResult;
import com.learn2playmusic.core.scoring.ScoredNote;
import com.learn2playmusic.core.scoring.ScoringEngine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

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

    private static Score scoreWithNotes(int count) {
        List<Note> notes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            notes.add(new Note(60, 261.626, i * 4, (i + 1) * 4, false, 1,
                    "quarter", "C", 0, 4));
        }
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        return new Score(4, measures, notes, 60.0, "Test", 0.0);
    }

    @Test
    void difficultyCapsAre500750And1000() {
        assertEquals(500.0, ScoringEngine.maxScore(Difficulty.EASY, 100), 0.01);
        assertEquals(750.0, ScoringEngine.maxScore(Difficulty.MEDIUM, 100), 0.01);
        assertEquals(1000.0, ScoringEngine.maxScore(Difficulty.HARD, 100), 0.01);
    }

    @Test
    void shortPiecesCannotEarnTheFullCap() {
        assertEquals(100.0, ScoringEngine.maxScore(Difficulty.HARD, 10), 0.01);
        assertTrue(ScoringEngine.maxScore(Difficulty.HARD, 10)
                < ScoringEngine.maxScore(Difficulty.HARD, 200));
    }

    @Test
    void perfectRunWithFullStreakReachesCap() {
        Score score = scoreWithNotes(10);
        int[][] detected = new int[10][2];
        for (int i = 0; i < 10; i++) {
            detected[i][0] = i * 1000;
            detected[i][1] = 60;
        }
        ScoreResult result = ScoringEngine.evaluatePerformance(score, detected, Difficulty.EASY);
        assertEquals(ScoringEngine.maxScore(Difficulty.EASY, 10), result.finalScore, 0.001);
        assertEquals(10, result.streakLength);
    }

    @Test
    void brokenStreakCannotReachCap() {
        Score score = scoreWithNotes(10);
        int[][] detected = new int[10][2];
        for (int i = 0; i < 10; i++) {
            detected[i][0] = i * 1000;
            detected[i][1] = (i == 5) ? 61 : 60;  // one wrong note breaks the streak
        }
        ScoreResult result = ScoringEngine.evaluatePerformance(score, detected, Difficulty.EASY);
        assertTrue(result.finalScore < ScoringEngine.maxScore(Difficulty.EASY, 10));
        assertEquals(5, result.streakLength);
    }
}
