package com.learn2playmusic.desktop.settings;

import com.learn2playmusic.core.exercise.PrimaVistaRange;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.audio.Metronome;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SessionSettingsTest {

    @TempDir
    Path tempDir;

    @Test
    void defaultsMatchTheCurrentGame() {
        SessionSettings s = SessionSettings.defaults();
        assertEquals(SessionSettings.Mode.GUIDED, s.getMode());
        assertFalse(s.isStartClick());
        assertEquals(SessionSettings.TempoSource.AUTO, s.getTempoSource());
        assertEquals(120.0, s.getManualBpm());
        assertEquals(Metronome.Sound.CLICK, s.getMetronomeSound());
        assertTrue(s.isPlayClick());
        assertEquals(2, s.getCountInBars());
        assertEquals(Difficulty.EASY, s.getDifficulty());
        assertEquals(440.0, s.getReferencePitchHz());
        assertTrue(s.isFitWidth());
        assertTrue(s.isRemember());
        assertEquals(0.0, s.getMicGainDb());
        assertEquals(TransposingInstrument.BARITONE_SAX, s.getTunerInstrument());
        assertEquals(SessionSettings.NOTE_CUTOFF_DEFAULT_DB, s.getNoteCutoffDb());
        assertEquals(SessionSettings.NOTE_START_DEFAULT_MS, s.getNoteStartMs());
        assertEquals(50, s.getNoteStartMs());
    }

    @Test
    void saveAndLoadRoundTrip() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings s = SessionSettings.defaults();
        s.applyValue(SessionSettings.KEY_MODE, "free");
        s.applyValue(SessionSettings.KEY_TEMPO, "144");
        s.applyValue(SessionSettings.KEY_METRO_SOUND, "COWBELL");
        s.applyValue(SessionSettings.KEY_PLAY_CLICK, "false");
        s.applyValue(SessionSettings.KEY_COUNT_IN, "4");
        s.applyValue(SessionSettings.KEY_DIFFICULTY, "hard");
        s.applyValue(SessionSettings.KEY_REF_PITCH, "442");
        s.applyValue(SessionSettings.KEY_ZOOM, "180");
        s.applyValue(SessionSettings.KEY_MIC_GAIN, "-9");
        s.applyValue(SessionSettings.KEY_NOTE_CUTOFF, "-34.5");
        s.applyValue(SessionSettings.KEY_NOTE_START_MS, "120");
        s.applyValue(SessionSettings.KEY_TUNER_INSTRUMENT, "tenor-sax");
        s.rememberScore("/tmp/example.mxl");
        s.save(file);

        SessionSettings loaded = SessionSettings.load(file);
        assertEquals(SessionSettings.Mode.FREE, loaded.getMode());
        assertEquals(SessionSettings.TempoSource.MANUAL, loaded.getTempoSource());
        assertEquals(144.0, loaded.getManualBpm());
        assertEquals(Metronome.Sound.COWBELL, loaded.getMetronomeSound());
        assertFalse(loaded.isPlayClick());
        assertEquals(4, loaded.getCountInBars());
        assertEquals(Difficulty.HARD, loaded.getDifficulty());
        assertEquals(442.0, loaded.getReferencePitchHz());
        assertFalse(loaded.isFitWidth());
        assertEquals(180, loaded.getZoomPercent());
        assertEquals(-9.0, loaded.getMicGainDb());
        assertEquals(-34.5, loaded.getNoteCutoffDb());
        assertEquals(120, loaded.getNoteStartMs());
        assertEquals(TransposingInstrument.TENOR_SAX, loaded.getTunerInstrument());
        assertEquals("/tmp/example.mxl", loaded.getScorePath());
        assertEquals(1, loaded.getRecentScores().size());
    }

    @Test
    void legacySilentMetronomeLoadsAsPlayClickOffAndKeepsASoundToRestore() throws IOException {
        Path file = tempDir.resolve("legacy.properties");
        Files.writeString(file, "metro-sound=NONE\n");

        SessionSettings loaded = SessionSettings.load(file);
        assertFalse(loaded.isPlayClick());
        assertEquals(Metronome.Sound.CLICK, loaded.getMetronomeSound(),
                "silent legacy value must not poison the sound picker");

        loaded.applyValue(SessionSettings.KEY_PLAY_CLICK, "true");
        assertTrue(loaded.isPlayClick());
        assertEquals(Metronome.Sound.CLICK, loaded.getMetronomeSound());
    }

    @Test
    void explicitPlayClickWinsOverLegacyNoneRegardlessOfFileOrder() throws IOException {
        for (String text : new String[] {
                "metro-sound=NONE\nplay-click=true\n",
                "play-click=true\nmetro-sound=NONE\n"}) {
            Path file = tempDir.resolve("both.properties");
            Files.writeString(file, text);
            SessionSettings loaded = SessionSettings.load(file);
            assertTrue(loaded.isPlayClick());
            assertEquals(Metronome.Sound.CLICK, loaded.getMetronomeSound());
        }
    }

    @Test
    void firstNoteModeKeepsCountInAvailableForOnDemandTriggers() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings s = SessionSettings.defaults();
        s.applyValue(SessionSettings.KEY_MODE, "first-note");
        s.applyValue(SessionSettings.KEY_COUNT_IN, "4");
        s.save(file);

        SessionSettings loaded = SessionSettings.load(file);
        assertEquals(SessionSettings.Mode.FIRST_NOTE, loaded.getMode());
        assertEquals(4, loaded.getCountInBars());
        assertTrue(loaded.isCountInAvailable());
        assertEquals(4, loaded.effectiveCountInBars());

        // Legacy underscore spelling is still accepted.
        loaded.applyValue(SessionSettings.KEY_MODE, "first_note");
        assertEquals(SessionSettings.Mode.FIRST_NOTE, loaded.getMode());
    }

    @Test
    void recentsAreCappedAtFive() {
        SessionSettings s = SessionSettings.defaults();
        for (int i = 0; i < 8; i++) {
            s.rememberScore("/tmp/score" + i + ".mxl");
        }
        assertEquals(5, s.getRecentScores().size());
        assertEquals("/tmp/score7.mxl", s.getRecentScores().get(0));
        assertEquals("/tmp/score3.mxl", s.getRecentScores().get(4));
    }

    @Test
    void invalidValuesAreRejected() {
        SessionSettings s = SessionSettings.defaults();
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_TEMPO, "999"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_COUNT_IN, "3"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_DIFFICULTY, "impossible"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_TEMPO, "NaN"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_REF_PITCH, "NaN"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_NOTE_CUTOFF, "1"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_NOTE_CUTOFF, "-49"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_NOTE_CUTOFF, "NaN"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_NOTE_START_MS, "19"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_NOTE_START_MS, "251"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue(SessionSettings.KEY_NOTE_START_MS, "fast"));
        assertThrows(IllegalArgumentException.class,
                () -> s.applyValue("unknown", "1"));
    }

    @Test
    void noteStartSetterClampsToSupportedRange() {
        SessionSettings s = SessionSettings.defaults();
        s.setNoteStartMs(20);
        assertEquals(20, s.getNoteStartMs());
        s.setNoteStartMs(250);
        assertEquals(250, s.getNoteStartMs());
        s.setNoteStartMs(5);
        assertEquals(SessionSettings.NOTE_START_MIN_MS, s.getNoteStartMs());
        s.setNoteStartMs(900);
        assertEquals(SessionSettings.NOTE_START_MAX_MS, s.getNoteStartMs());
    }

    @Test
    void resetToDefaultsClearsEverythingInPlace() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings s = SessionSettings.defaults();
        s.rememberScore("/tmp/score.mxl");
        s.applyValue(SessionSettings.KEY_MODE, "free");
        s.applyValue(SessionSettings.KEY_START_CLICK, "true");
        s.applyValue(SessionSettings.KEY_TEMPO, "144");
        s.applyValue(SessionSettings.KEY_METRO_SOUND, "COWBELL");
        s.applyValue(SessionSettings.KEY_PLAY_CLICK, "false");
        s.applyValue(SessionSettings.KEY_COUNT_IN, "4");
        s.applyValue(SessionSettings.KEY_DIFFICULTY, "hard");
        s.applyValue(SessionSettings.KEY_PITCH_CENTS, "70");
        s.applyValue(SessionSettings.KEY_TIMING_MS, "40");
        s.applyValue(SessionSettings.KEY_MIC_DEVICE, "USB Mic");
        s.applyValue(SessionSettings.KEY_REF_PITCH, "442");
        s.applyValue(SessionSettings.KEY_THEME, "dark");
        s.applyValue(SessionSettings.KEY_ZOOM, "180");
        s.applyValue(SessionSettings.KEY_FEEDBACK, "false");
        s.applyValue(SessionSettings.KEY_REMEMBER, "false");
        s.applyValue(SessionSettings.KEY_MIC_GAIN, "-9");
        s.applyValue(SessionSettings.KEY_NOTE_CUTOFF, "-36");
        s.applyValue(SessionSettings.KEY_NOTE_START_MS, "140");
        s.applyValue(SessionSettings.KEY_TUNER_INSTRUMENT, "alto-sax");
        s.markCliOverride(SessionSettings.KEY_DIFFICULTY);
        s.save(file);

        s.resetToDefaults();
        SessionSettings defaults = SessionSettings.defaults();
        assertEquals(defaults.getMode(), s.getMode());
        assertFalse(s.isStartClick());
        assertEquals(defaults.getTempoSource(), s.getTempoSource());
        assertEquals(defaults.getManualBpm(), s.getManualBpm());
        assertEquals(defaults.getMetronomeSound(), s.getMetronomeSound());
        assertTrue(s.isPlayClick());
        assertEquals(defaults.getCountInBars(), s.getCountInBars());
        assertEquals(Difficulty.EASY, s.getDifficulty());
        assertEquals(defaults.getPitchCents(), s.getPitchCents());
        assertEquals(defaults.getTimingMs(), s.getTimingMs());
        assertEquals(defaults.getMicDevice(), s.getMicDevice());
        assertEquals(defaults.getReferencePitchHz(), s.getReferencePitchHz());
        assertEquals(defaults.getTheme(), s.getTheme());
        assertEquals(defaults.isFitWidth(), s.isFitWidth());
        assertEquals(defaults.getZoomPercent(), s.getZoomPercent());
        assertEquals(defaults.isShowFeedback(), s.isShowFeedback());
        assertEquals(defaults.isRemember(), s.isRemember());
        assertEquals(defaults.getMicGainDb(), s.getMicGainDb());
        assertEquals(defaults.getNoteCutoffDb(), s.getNoteCutoffDb());
        assertEquals(defaults.getNoteStartMs(), s.getNoteStartMs());
        assertEquals(TransposingInstrument.BARITONE_SAX, s.getTunerInstrument());
        assertNull(s.getScorePath());
        assertNull(s.getExerciseId());
        assertEquals(0, s.getExerciseProgressPercent("scales/c-major"));
        assertTrue(s.getRecentScores().isEmpty());
        assertFalse(s.hasCliOverride(SessionSettings.KEY_DIFFICULTY));
    }

    @Test
    void generatedExerciseSelectionSurvivesSaveAndIsClearedByCustomScores() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings s = SessionSettings.defaults();
        s.selectExercise("scales/c-major", "/tmp/cache/scales/c-major.xml");
        s.save(file);

        SessionSettings loaded = SessionSettings.load(file);
        assertEquals("scales/c-major", loaded.getExerciseId());
        assertEquals("/tmp/cache/scales/c-major.xml", loaded.getScorePath());
        assertTrue(loaded.getRecentScores().isEmpty(), "generated exercises are not recents");

        loaded.rememberScore("/tmp/custom.mxl");
        assertNull(loaded.getExerciseId());
        assertEquals("/tmp/custom.mxl", loaded.getScorePath());
        assertEquals(1, loaded.getRecentScores().size());

        loaded.selectExercise("arpeggios/c-major", "/tmp/cache/arpeggios/c-major.xml");
        loaded.chooseScorePath("/tmp/recent.mxl");
        assertNull(loaded.getExerciseId());
        assertEquals("/tmp/recent.mxl", loaded.getScorePath());
    }

    @Test
    void exerciseProgressStoresOnlyImprovementsAndClampsToPercent() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings s = SessionSettings.defaults();
        assertTrue(s.recordExerciseProgress("scales/c-major", 0.40));
        assertEquals(40, s.getExerciseProgressPercent("scales/c-major"));
        assertEquals(0.40, s.getExerciseProgress("scales/c-major"), 0.001);
        assertFalse(s.recordExerciseProgress("scales/c-major", 0.20), "progress never goes backwards");
        assertEquals(40, s.getExerciseProgressPercent("scales/c-major"));
        assertTrue(s.recordExerciseProgress("scales/c-major", 1.5), "clamped to 100%");
        assertEquals(100, s.getExerciseProgressPercent("scales/c-major"));
        assertFalse(s.recordExerciseProgress("scales/c-major", 0.9));

        s.save(file);
        SessionSettings loaded = SessionSettings.load(file);
        assertEquals(100, loaded.getExerciseProgressPercent("scales/c-major"));
        assertEquals(0, loaded.getExerciseProgressPercent("scales/g-major"));
    }

    @Test
    void malformedProgressEntriesAreIgnoredIndividually() {
        SessionSettings s = SessionSettings.defaults();
        s.applyValue(SessionSettings.KEY_EXERCISE_PROGRESS,
                "scales/c-major=60|bad|scales/g-major=abc|arpeggios/c-major=150|octave-jumps/c=25");
        assertEquals(60, s.getExerciseProgressPercent("scales/c-major"));
        assertEquals(0, s.getExerciseProgressPercent("scales/g-major"));
        assertEquals(0, s.getExerciseProgressPercent("arpeggios/c-major"));
        assertEquals(25, s.getExerciseProgressPercent("octave-jumps/c"));
    }

    @Test
    void primaVistaRangeDefaultsToTheInstrumentAndPersistsClamped() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings s = SessionSettings.defaults();
        PrimaVistaRange full = s.getPrimaVistaRange(TransposingInstrument.BARITONE_SAX);
        assertEquals(TransposingInstrument.BARITONE_SAX.lowestPlayableWrittenMidi(), full.lowMidi());
        assertEquals(TransposingInstrument.BARITONE_SAX.highestPlayableWrittenMidi(), full.highMidi());

        s.setPrimaVistaRange(55, 74);
        assertEquals(57, s.getPrimaVistaRange(TransposingInstrument.BARITONE_SAX).lowMidi());
        assertEquals(74, s.getPrimaVistaRange(TransposingInstrument.BARITONE_SAX).highMidi());
        // Alto sax's written range starts higher, so the low bound clamps to it.
        assertEquals(58, s.getPrimaVistaRange(TransposingInstrument.ALTO_SAX).lowMidi());
        assertEquals(74, s.getPrimaVistaRange(TransposingInstrument.ALTO_SAX).highMidi());
        // Concert Pitch has no playable range and falls back to its own bounds.
        PrimaVistaRange concertDefaults = SessionSettings.defaults()
                .getPrimaVistaRange(TransposingInstrument.CONCERT);
        assertEquals(PrimaVistaRange.CONCERT_FALLBACK_LOW_MIDI, concertDefaults.lowMidi());
        assertEquals(PrimaVistaRange.CONCERT_FALLBACK_HIGH_MIDI, concertDefaults.highMidi());

        s.save(file);
        SessionSettings loaded = SessionSettings.load(file);
        assertEquals(57, loaded.getPrimaVistaRange(TransposingInstrument.BARITONE_SAX).lowMidi());
        assertEquals(74, loaded.getPrimaVistaRange(TransposingInstrument.BARITONE_SAX).highMidi());

        loaded.resetToDefaults();
        assertEquals(full, loaded.getPrimaVistaRange(TransposingInstrument.BARITONE_SAX));
    }

    @Test
    void oldPrimaVistaProgressFromEarlierVersionsIsClearedOnceThenNewPercentPersists() throws IOException {
        Path file = tempDir.resolve("legacy.properties");
        // Version 2 stored Prima Vista progress as % of the note-only 320 max.
        // It cannot be compared to the current 420-point total (with time bonus).
        Files.writeString(file,
                "progress-version=2\n"
                        + "exercise-progress=prima-vista/whole=78|scales/c-major=60\n");

        SessionSettings migrated = SessionSettings.load(file);
        assertEquals(0, migrated.getExerciseProgressPercent("prima-vista/whole"));
        assertEquals(60, migrated.getExerciseProgressPercent("scales/c-major"));

        migrated.recordExerciseProgress("prima-vista/whole", 0.42);
        migrated.save(file);

        SessionSettings reloaded = SessionSettings.load(file);
        assertEquals(42, reloaded.getExerciseProgressPercent("prima-vista/whole"));
        assertEquals(60, reloaded.getExerciseProgressPercent("scales/c-major"));
    }

    @Test
    void legacyRecordingSettingsAreIgnored() throws IOException {
        Path file = tempDir.resolve("legacy-record.properties");
        Files.writeString(file, "record=true\nrecord-dir=/tmp/takes\n");
        SessionSettings loaded = SessionSettings.load(file);
        assertEquals(SessionSettings.defaults().getMode(), loaded.getMode());
        assertFalse(loaded.hasAnyCliOverride());
    }
}
