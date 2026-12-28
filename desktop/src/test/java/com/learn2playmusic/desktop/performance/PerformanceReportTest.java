package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.core.scoring.Difficulty;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceReportTest {

    private static PerformanceReport.NoteResult note(int number, int expectedMidi,
                                                     int detectedMidi, int pitchCents,
                                                     int timingMs, int expectedMs,
                                                     int playedMs, boolean correct,
                                                     boolean pitchCorrect,
                                                     boolean timingCorrect,
                                                     boolean timingJudged, double quality) {
        return new PerformanceReport.NoteResult(number, 1,
                expectedMidi, detectedMidi, 87.31, 98.0,
                pitchCents, timingMs, 500, expectedMs, playedMs,
                correct, pitchCorrect, timingCorrect, timingJudged, quality);
    }

    @Test
    void aggregatesGoodWrongPitchAndTimingErrors() {
        PerformanceReport report = new PerformanceReport(
                "Test Piece", Difficulty.MEDIUM, -21.0, 72.0,
                120.0, 750.0, 4, 5_500L,
                List.of(
                        note(1, 41, 41, 0, 0, 833, 800, true, true, true, true, 1.0),
                        note(2, 41, 43, 200, 400, 800, 700, false, false, false, true, 0.0)));

        assertEquals(2, report.notes().size());
        assertEquals(1, report.goodNoteCount());
        assertEquals(1, report.wrongNoteCount());
        assertEquals(1, report.pitchErrorCount());
        assertEquals(1, report.timingErrorCount());
        assertEquals(16.0, report.scorePercent(), 0.001);
        assertEquals(816.5, report.averageExpectedDurationMs(), 0.1);
        assertEquals(750.0, report.averagePlayedDurationMs(), 0.1);
    }

    @Test
    void detailsShowExpectedAndPlayedWrittenPitchesAndDurations() {
        PerformanceReport report = new PerformanceReport(
                "Sight Reading", Difficulty.HARD, -21.0, 72.0,
                100.0, 320.0, 1, 1_500L,
                List.of(
                        note(1, 41, 41, 0, 0, 833, 800, true, true, true, true, 1.0),
                        note(2, 41, 43, 200, 400, 800, 700, false, false, false, true, 0.0)));

        String text = report.detailsText();
        assertTrue(text.contains("Sight Reading"));
        assertTrue(text.contains("Score: 100 / 320 (31.3%)"));
        assertTrue(text.contains("Good notes: 1"));
        assertTrue(text.contains("Wrong notes: 1"));
        assertTrue(text.contains("Pitch errors: 1"));
        assertTrue(text.contains("Timing errors: 1"));
        assertTrue(text.contains("Total time: 1.50 s"));
        // Sounding MIDI 41 with -21 transpose is written D4; 43 is E4.
        assertTrue(text.contains("D4 [MIDI 41"));
        assertTrue(text.contains("E4 [MIDI 43"));
        assertTrue(text.contains("WRONG PITCH, LATE"));
        assertTrue(text.contains("+200 cents"));
        assertTrue(text.contains("+400 ms (WRONG)"));
        assertTrue(text.contains("expected 800 ms, played 700 ms"));
        assertTrue(text.contains("credit 100%"));
    }

    @Test
    void timeBonusAddsToFinalScoreAndDetails() {
        PerformanceReport base = new PerformanceReport(
                "Sight Reading", Difficulty.EASY, -21.0, 72.0,
                250.0, 320.0, 9, 60_000L,
                List.of(note(1, 41, 41, 0, 0, 833, 800,
                        true, true, true, false, 1.0)));
        PerformanceReport report = base.withTimeBonus(
                82, PrimaVistaTimeBonus.MAX_BONUS, PrimaVistaTimeBonus.IDEAL_DURATION_MS);

        assertTrue(report.hasTimeBonus());
        assertEquals(250.0, report.noteScore(), 0.001);
        assertEquals(320.0, report.noteMaxScore(), 0.001);
        assertEquals(82, report.timeBonus());
        assertEquals(100, report.timeBonusMax());
        assertEquals(332.0, report.score(), 0.001);
        assertEquals(420.0, report.maxScore(), 0.001);
        assertEquals(79.0476, report.scorePercent(), 0.001);

        String text = report.detailsText();
        assertTrue(text.contains("Note score: 250 / 320"));
        assertTrue(text.contains("Time bonus: +82 / 100"));
        assertTrue(text.contains("Final score: 332 / 420 (79.0%)"));
        assertTrue(text.contains("finished in 60.00 s"));
        assertTrue(text.contains("drains to 0 at 106.67 s"));
    }

    @Test
    void easyDetailsExplainTimingIsNotJudged() {
        PerformanceReport report = new PerformanceReport(
                "Easy Piece", Difficulty.EASY, 0.0, 60.0,
                5.0, 10.0, 1, 400L,
                List.of(note(1, 60, 60, 0, 20, 1000, 400,
                        true, true, true, false, 1.0)));
        String text = report.detailsText();
        assertTrue(text.contains("Easy judges pitch only"));
        assertTrue(text.contains("not judged (Easy, +20 ms)"));
        assertEquals(0, report.timingErrorCount());
    }
}
