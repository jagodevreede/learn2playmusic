package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.util.UiFormatting;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Immutable summary of one scored play-through: the aggregate score, how many
 * notes were right/wrong, and one detailed result per judged note (including
 * measured note duration and the reason a note was rejected).
 */
public final class PerformanceReport {

    /** One judged note, with the expected and actually detected performance. */
    public record NoteResult(
            int noteNumber,
            int measureNumber,
            int expectedMidi,
            int detectedMidi,
            double expectedFrequencyHz,
            double detectedFrequencyHz,
            int pitchCentsDeviation,
            int timingMsDeviation,
            int detectedAtMs,
            int expectedDurationMs,
            int playedDurationMs,
            boolean correct,
            boolean pitchCorrect,
            boolean timingCorrect,
            boolean timingJudged,
            double quality) { }

    private static final int IMPLAUSIBLE_DEVIATION = 1_000_000;

    private final String title;
    private final Difficulty difficulty;
    private final double transposeSemitones;
    private final double tempoBpm;
    private final double noteScore;
    private final double noteMaxScore;
    private final int timeBonus;
    private final int timeBonusMax;
    private final double idealDurationMs;
    private final int bestStreak;
    private final long totalPlayedMs;
    private final List<NoteResult> notes;

    public PerformanceReport(String title, Difficulty difficulty, double transposeSemitones,
                             double tempoBpm, double score, double maxScore, int bestStreak,
                             long totalPlayedMs, List<NoteResult> notes) {
        this(title, difficulty, transposeSemitones, tempoBpm,
                score, maxScore, 0, 0, 0.0, bestStreak, totalPlayedMs, notes);
    }

    private PerformanceReport(String title, Difficulty difficulty, double transposeSemitones,
                              double tempoBpm, double noteScore, double noteMaxScore,
                              int timeBonus, int timeBonusMax, double idealDurationMs,
                              int bestStreak, long totalPlayedMs, List<NoteResult> notes) {
        this.title = title == null || title.isBlank() ? "Untitled" : title;
        this.difficulty = difficulty == null ? Difficulty.EASY : difficulty;
        this.transposeSemitones = transposeSemitones;
        this.tempoBpm = tempoBpm;
        this.noteScore = noteScore;
        this.noteMaxScore = noteMaxScore;
        this.timeBonusMax = Math.max(0, timeBonusMax);
        this.timeBonus = Math.max(0, Math.min(this.timeBonusMax, timeBonus));
        this.idealDurationMs = Math.max(0.0, idealDurationMs);
        this.bestStreak = bestStreak;
        this.totalPlayedMs = Math.max(0L, totalPlayedMs);
        this.notes = List.copyOf(notes == null ? List.of() : notes);
    }

    /** Return a copy of this report with Prima Vista's time bonus applied. */
    public PerformanceReport withTimeBonus(int bonus, int maxBonus, double idealMs) {
        return new PerformanceReport(title, difficulty, transposeSemitones, tempoBpm,
                noteScore, noteMaxScore, bonus, maxBonus, idealMs,
                bestStreak, totalPlayedMs, notes);
    }

    public String title() { return title; }
    public Difficulty difficulty() { return difficulty; }
    public double transposeSemitones() { return transposeSemitones; }
    public double tempoBpm() { return tempoBpm; }
    /** Final score, including any time bonus. */
    public double score() { return noteScore + timeBonus; }
    /** Maximum total score, including any time-bonus maximum. */
    public double maxScore() { return noteMaxScore + timeBonusMax; }
    public double noteScore() { return noteScore; }
    public double noteMaxScore() { return noteMaxScore; }
    public int timeBonus() { return timeBonus; }
    public int timeBonusMax() { return timeBonusMax; }
    public boolean hasTimeBonus() { return timeBonusMax > 0; }
    public double idealDurationMs() { return idealDurationMs; }
    public int bestStreak() { return bestStreak; }
    public long totalPlayedMs() { return totalPlayedMs; }
    public List<NoteResult> notes() { return notes; }

    public double scorePercent() {
        double max = maxScore();
        double total = score();
        if (max <= 0.0 || !Double.isFinite(total)) return 0.0;
        return Math.max(0.0, Math.min(100.0, total / max * 100.0));
    }

    public int goodNoteCount() {
        int count = 0;
        for (NoteResult note : notes) if (note.correct()) count++;
        return count;
    }

    public int wrongNoteCount() {
        return notes.size() - goodNoteCount();
    }

    public int pitchErrorCount() {
        int count = 0;
        for (NoteResult note : notes) if (!note.pitchCorrect()) count++;
        return count;
    }

    public int timingErrorCount() {
        int count = 0;
        for (NoteResult note : notes) {
            if (note.timingJudged() && !note.timingCorrect()) count++;
        }
        return count;
    }

    public double averageExpectedDurationMs() {
        if (notes.isEmpty()) return 0.0;
        long total = 0;
        for (NoteResult note : notes) total += Math.max(0, note.expectedDurationMs());
        return total / (double) notes.size();
    }

    public double averagePlayedDurationMs() {
        if (notes.isEmpty()) return 0.0;
        long total = 0;
        for (NoteResult note : notes) total += Math.max(0, note.playedDurationMs());
        return total / (double) notes.size();
    }

    /** Full, selectable per-note trace for the summary's Details view. */
    public String detailsText() {
        StringBuilder out = new StringBuilder(16 * 1024);
        out.append("Performance details \u2014 ").append(title).append('\n');
        if (hasTimeBonus()) {
            out.append(String.format(Locale.ROOT,
                    "Difficulty: %s  |  Tempo: %.0f BPM%n",
                    difficulty.name(), tempoBpm));
            out.append(String.format(Locale.ROOT,
                    "Note score: %.0f / %.0f  |  Time bonus: +%d / %d  |  Final score: %.0f / %.0f (%.1f%%)%n",
                    noteScore, noteMaxScore, timeBonus, timeBonusMax,
                    score(), maxScore(), scorePercent()));
            out.append(String.format(Locale.ROOT,
                    "Time bonus: full %d through %.2f s (ideal 72 BPM score time), drains to 0 at %.2f s; finished in %.2f s%n",
                    timeBonusMax, idealDurationMs / 1000.0,
                    idealDurationMs * 2.0 / 1000.0, totalPlayedMs / 1000.0));
        } else {
            out.append(String.format(Locale.ROOT,
                    "Difficulty: %s  |  Tempo: %.0f BPM  |  Score: %.0f / %.0f (%.1f%%)%n",
                    difficulty.name(), tempoBpm, score(), maxScore(), scorePercent()));
        }
        out.append(String.format(Locale.ROOT,
                "Good notes: %d  |  Wrong notes: %d  |  Pitch errors: %d  |  Timing errors: %d  |  Best streak: %d%n",
                goodNoteCount(), wrongNoteCount(), pitchErrorCount(), timingErrorCount(), bestStreak));
        out.append(String.format(Locale.ROOT,
                "Total time: %.2f s  |  Average note: expected %.0f ms, played %.0f ms%n",
                totalPlayedMs / 1000.0, averageExpectedDurationMs(), averagePlayedDurationMs()));
        if (difficulty == Difficulty.EASY) {
            out.append("Easy judges pitch only: timing is measured for information but not judged.%n");
        }
        if (Math.abs(transposeSemitones) > 0.001) {
            out.append(String.format(Locale.ROOT,
                    "Note names are written pitches for the selected instrument (transposition %+.0f semitones); "
                            + "sounding MIDI and frequency are shown in brackets.%n",
                    transposeSemitones));
        }
        out.append('\n');
        out.append(String.format(Locale.ROOT,
                "%-4s %-4s %-36s %-36s %-24s %-13s %-34s %s%n",
                "#", "Bar", "Expected", "Played", "Result", "Pitch dev", "Timing", "Duration / credit"));
        out.append("-".repeat(180)).append('\n');
        for (NoteResult note : notes) {
            out.append(String.format(Locale.ROOT,
                    "#%-3d %-4d %-36s %-36s %-24s %-13s %-34s expected %d ms, played %d ms | credit %.0f%%%n",
                    note.noteNumber(),
                    note.measureNumber(),
                    expectedLabel(note),
                    detectedLabel(note),
                    resultLabel(note),
                    signed(note.pitchCentsDeviation(), " cents"),
                    timingLabel(note),
                    Math.max(0, note.expectedDurationMs()),
                    Math.max(0, note.playedDurationMs()),
                    Math.max(0.0, Math.min(1.0, note.quality())) * 100.0));
        }
        return out.toString();
    }

    private String expectedLabel(NoteResult note) {
        if (note.expectedMidi() < 0) return "none";
        return noteLabel(note.expectedMidi(), note.expectedFrequencyHz());
    }

    private String detectedLabel(NoteResult note) {
        if (note.detectedMidi() < 0) return "none";
        return noteLabel(note.detectedMidi(), note.detectedFrequencyHz());
    }

    private String noteLabel(int soundingMidi, double frequencyHz) {
        int writtenMidi = (int) Math.round(soundingMidi - transposeSemitones);
        return String.format(Locale.ROOT, "%s [MIDI %d, %.2f Hz]",
                UiFormatting.writtenNoteLabel(writtenMidi), soundingMidi, frequencyHz);
    }

    private String resultLabel(NoteResult note) {
        if (note.correct()) return "OK";
        List<String> reasons = new ArrayList<>();
        if (!note.pitchCorrect()) reasons.add("WRONG PITCH");
        if (note.timingJudged() && !note.timingCorrect()) {
            int timing = note.timingMsDeviation();
            if (plausible(timing) && timing != 0) {
                reasons.add(timing > 0 ? "LATE" : "EARLY");
            } else {
                reasons.add("WRONG TIMING");
            }
        }
        if (reasons.isEmpty()) reasons.add("WRONG");
        return String.join(", ", reasons);
    }

    private String timingLabel(NoteResult note) {
        int timing = note.timingMsDeviation();
        if (note.timingJudged()) {
            return signed(timing, " ms") + (note.timingCorrect() ? " (ok)" : " (WRONG)");
        }
        String reason = difficulty == Difficulty.EASY ? "Easy" : "first note";
        if (plausible(timing)) {
            return "not judged (" + reason + ", " + signed(timing, " ms") + ")";
        }
        return "not judged (" + reason + ")";
    }

    private static String signed(int value, String unit) {
        if (!plausible(value)) return "n/a";
        return String.format(Locale.ROOT, "%+d%s", value, unit);
    }

    private static boolean plausible(int deviation) {
        return Math.abs(deviation) < IMPLAUSIBLE_DEVIATION;
    }
}
