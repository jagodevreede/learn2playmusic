package com.learn2playmusic.core;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.ScoreResult;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoringEngine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ScoreEvaluationTest {

    @Test
    void perfectScoreTwoNotes() {
        List<Note> notes = new ArrayList<>();
        notes.add(new Note(60, 261.626, 0, 4, false, 1, "quarter", "C", 0, 4));
        notes.add(new Note(62, 293.665, 4, 8, false, 1, "quarter", "D", 0, 4));
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        Score score = new Score(4, measures, notes, 60.0, "Test", 0.0);

        int[][] detectedNotes = {
                {0, 60},
                {1000, 62}
        };

        ScoreResult result = ScoringEngine.evaluatePerformance(score, detectedNotes, Difficulty.HARD);
        System.out.println(result);
        assertEquals(ScoringEngine.maxScore(Difficulty.HARD, 2), result.finalScore, 0.01);
        assertEquals(2, result.streakLength);
        assertFalse(result.hadStreak);
    }

    @Test
    void allMissedScore() {
        List<Note> notes = new ArrayList<>();
        notes.add(new Note(60, 261.626, 0, 4, false, 1, "quarter", "C", 0, 4));
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        Score score = new Score(4, measures, notes, 60.0, "Test", 0.0);

        int[][] detectedNotes = {{-1, -1}};

        ScoreResult result = ScoringEngine.evaluatePerformance(score, detectedNotes, Difficulty.HARD);
        System.out.println(result);
        assertEquals(0.0, result.baseScore, 0.01);
        assertEquals(0.0, result.finalScore, 0.01);
        assertEquals(0, result.streakLength);
        assertFalse(result.hadStreak);
    }

    @Test
    void observedRestsKeepTheStreakAndReachCap() {
        List<Note> notes = new ArrayList<>();
        notes.add(new Note(60, 261.626, 0, 4, false, 1, "quarter", "C", 0, 4));
        notes.add(new Note(-1, 0, 4, 8, true, 1, "quarter", "", 0, -1));
        notes.add(new Note(62, 293.665, 8, 12, false, 1, "quarter", "D", 0, 4));
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        Score score = new Score(4, measures, notes, 60.0, "Test", 0.0);

        int[][] detectedNotes = {{0, 60}, {-1, -1}, {2000, 62}};

        ScoreResult result = ScoringEngine.evaluatePerformance(score, detectedNotes, Difficulty.EASY);
        assertTrue(result.notes[1].wasCorrect, "silence during a rest is correct");
        assertEquals(ScoringEngine.maxScore(Difficulty.EASY, 3), result.finalScore, 0.01);
        assertEquals(3, result.streakLength);
    }

    @Test
    void notePlayedDuringRestIsAMiss() {
        List<Note> notes = new ArrayList<>();
        notes.add(new Note(60, 261.626, 0, 4, false, 1, "quarter", "C", 0, 4));
        notes.add(new Note(-1, 0, 4, 8, true, 1, "quarter", "", 0, -1));
        notes.add(new Note(62, 293.665, 8, 12, false, 1, "quarter", "D", 0, 4));
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        Score score = new Score(4, measures, notes, 60.0, "Test", 0.0);

        int[][] detectedNotes = {{0, 60}, {1000, 60}, {2000, 62}};

        ScoreResult result = ScoringEngine.evaluatePerformance(score, detectedNotes, Difficulty.EASY);
        assertFalse(result.notes[1].wasCorrect, "playing during a rest is a miss");
        assertTrue(result.finalScore < ScoringEngine.maxScore(Difficulty.EASY, 3));
        assertEquals(1, result.streakLength, "the rest breaks the streak");
    }

    @Test
    void halfScoreOneOfTwoCorrect() {
        List<Note> notes = new ArrayList<>();
        notes.add(new Note(60, 261.626, 0, 4, false, 1, "quarter", "C", 0, 4));
        notes.add(new Note(62, 293.665, 4, 8, false, 1, "quarter", "D", 0, 4));
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        Score score = new Score(4, measures, notes, 60.0, "Test", 0.0);

        int[][] detectedNotes = {
                {0, 60},
                {-1, -1}
        };

        ScoreResult result = ScoringEngine.evaluatePerformance(score, detectedNotes, Difficulty.HARD);
        System.out.println(result);
        assertEquals(ScoringEngine.maxScore(Difficulty.HARD, 2) / 2.05,
                result.finalScore, 0.01);
    }
}
