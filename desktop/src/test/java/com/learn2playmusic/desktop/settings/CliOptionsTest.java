package com.learn2playmusic.desktop.settings;

import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.audio.Metronome;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class CliOptionsTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesPositionalScoreAndLongOptions() {
        CliOptions cli = CliOptions.parse(new String[]{
                "/tmp/score.mxl", "--mode", "free", "--tempo=132",
                "--metro-sound", "WOODBLOCK", "--count-in", "4",
                "--difficulty", "hard", "--feedback=false",
                "--no-save", "--autostart"
        });
        assertFalse(cli.hasErrors());
        assertTrue(cli.autoStart);
        assertTrue(cli.noSave);
        assertEquals(7, cli.overrides.size());

        SessionSettings s = SessionSettings.defaults();
        cli.applyTo(s);
        assertEquals("/tmp/score.mxl", s.getScorePath());
        assertEquals(SessionSettings.Mode.FREE, s.getMode());
        assertEquals(SessionSettings.TempoSource.MANUAL, s.getTempoSource());
        assertEquals(132.0, s.getManualBpm());
        assertEquals(Metronome.Sound.WOODBLOCK, s.getMetronomeSound());
        assertEquals(4, s.getCountInBars());
        assertEquals(Difficulty.HARD, s.getDifficulty());
        assertFalse(s.isShowFeedback());
    }

    @Test
    void cliOverridesAreOneOffUnlessEditedInTheUi() throws IOException {
        Path file = tempDir.resolve("settings.properties");
        SessionSettings.defaults().save(file);

        CliOptions cli = CliOptions.parse(new String[]{
                "--score", "/tmp/cli.mxl", "--mode", "free",
                "--start-click=true",
                "--tempo", "180", "--metro-sound", "WOODBLOCK", "--count-in", "4",
                "--difficulty", "hard", "--pitch-cents", "70", "--timing-ms", "40",
                "--mic-device", "USB Mic", "--ref-pitch", "442", "--theme", "dark",
                "--zoom", "200", "--feedback=false", "--remember=false",
                "--mic-gain", "-9",
                "--tuner-instrument", "alto-sax"});
        assertFalse(cli.hasErrors(), () -> String.join(", ", cli.errors));
        SessionSettings s = SessionSettings.load(file);
        cli.applyTo(s);
        assertEquals(Difficulty.HARD, s.getDifficulty());
        assertTrue(s.hasCliOverride(SessionSettings.KEY_DIFFICULTY));

        // Saving as-is must not change the persisted file.
        s.save(file);
        SessionSettings reloaded = SessionSettings.load(file);
        assertEquals(SessionSettings.defaults().getMode(), reloaded.getMode());
        assertFalse(reloaded.isStartClick());
        assertEquals(SessionSettings.TempoSource.AUTO, reloaded.getTempoSource());
        assertEquals(Metronome.Sound.CLICK, reloaded.getMetronomeSound());
        assertEquals(2, reloaded.getCountInBars());
        assertEquals(Difficulty.EASY, reloaded.getDifficulty());
        assertEquals(50, reloaded.getPitchCents());
        assertEquals(30, reloaded.getTimingMs());
        assertEquals("System default", reloaded.getMicDevice());
        assertEquals(440.0, reloaded.getReferencePitchHz());
        assertEquals(SessionSettings.Theme.LIGHT, reloaded.getTheme());
        assertTrue(reloaded.isFitWidth());
        assertTrue(reloaded.isShowFeedback());
        assertTrue(reloaded.isRemember());
        assertEquals(0.0, reloaded.getMicGainDb());
        assertEquals(SessionSettings.NOTE_START_DEFAULT_MS, reloaded.getNoteStartMs());
        assertEquals(TransposingInstrument.BARITONE_SAX, reloaded.getTunerInstrument());
        assertNull(reloaded.getScorePath());

        // Once the user edits the field, the new value becomes the saved default.
        s.applyValue(SessionSettings.KEY_DIFFICULTY, "medium");
        s.clearCliOverride(SessionSettings.KEY_DIFFICULTY);
        s.save(file);
        assertEquals(Difficulty.MEDIUM, SessionSettings.load(file).getDifficulty());
    }

    @Test
    void firstNoteModeIsParsedAndKeepsCountInForOnDemandTriggers() {
        CliOptions cli = CliOptions.parse(new String[]{
                "--mode", "first-note", "--count-in", "4"});
        assertFalse(cli.hasErrors());
        SessionSettings s = SessionSettings.defaults();
        cli.applyTo(s);
        assertEquals(SessionSettings.Mode.FIRST_NOTE, s.getMode());
        assertEquals(4, s.getCountInBars());
        assertEquals(4, s.effectiveCountInBars());
    }

    @Test
    void recordingOptionsWereRemoved() {
        CliOptions cli = CliOptions.parse(new String[]{
                "--record", "--record-dir=/tmp/takes"});
        assertTrue(cli.hasErrors());
        assertEquals(2, cli.errors.size());
        assertTrue(cli.overrides.isEmpty());
    }

    @Test
    void micGainOptionIsParsed() {
        CliOptions cli = CliOptions.parse(new String[]{"--mic-gain", "-9"});
        assertFalse(cli.hasErrors());
        SessionSettings s = SessionSettings.defaults();
        cli.applyTo(s);
        assertEquals(-9.0, s.getMicGainDb());
        assertTrue(s.hasCliOverride(SessionSettings.KEY_MIC_GAIN));
    }

    @Test
    void noteCutoffOptionIsParsed() {
        CliOptions cli = CliOptions.parse(new String[]{"--note-cutoff", "-25.5"});
        assertFalse(cli.hasErrors());
        SessionSettings s = SessionSettings.defaults();
        cli.applyTo(s);
        assertEquals(-25.5, s.getNoteCutoffDb());
        assertTrue(s.hasCliOverride(SessionSettings.KEY_NOTE_CUTOFF));
    }

    @Test
    void noteStartOptionIsParsed() {
        CliOptions cli = CliOptions.parse(new String[]{"--note-start-ms", "80"});
        assertFalse(cli.hasErrors());
        SessionSettings s = SessionSettings.defaults();
        cli.applyTo(s);
        assertEquals(80, s.getNoteStartMs());
        assertTrue(s.hasCliOverride(SessionSettings.KEY_NOTE_START_MS));
    }

    @Test
    void tunerInstrumentOptionIsParsed() {
        CliOptions cli = CliOptions.parse(new String[]{"--tuner-instrument", "alto-sax"});
        assertFalse(cli.hasErrors());
        SessionSettings s = SessionSettings.defaults();
        cli.applyTo(s);
        assertEquals(TransposingInstrument.ALTO_SAX, s.getTunerInstrument());
        assertTrue(s.hasCliOverride(SessionSettings.KEY_TUNER_INSTRUMENT));
    }

    @Test
    void reportsUnknownOptionsAndMissingValues() {
        CliOptions cli = CliOptions.parse(new String[]{"--bogus", "--tempo"});
        assertTrue(cli.hasErrors());
        assertEquals(2, cli.errors.size());

        CliOptions shortUnknown = CliOptions.parse(new String[]{"-x"});
        assertEquals(List.of("Unknown option: -x"), shortUnknown.errors);
    }

    @Test
    void reportsMissingSettingsFileWithoutConsumingNextOption() {
        CliOptions cli = CliOptions.parse(new String[]{"--settings-file", "--help"});

        assertTrue(cli.help);
        assertNull(cli.settingsFile);
        assertEquals(List.of("--settings-file needs a path"), cli.errors);
    }

    @Test
    void reportsInvalidValuesAtParseTime() {
        CliOptions cli = CliOptions.parse(new String[]{
                "--tempo", "999", "--count-in", "3", "--mic-gain", "NaN",
                "--note-cutoff", "12", "--note-start-ms", "5", "--remember=maybe"});
        assertTrue(cli.hasErrors());
        assertEquals(6, cli.errors.size());
        assertTrue(cli.overrides.isEmpty());
    }

    @Test
    void helpAndResetFlagsAreRecognised() {
        CliOptions cli = CliOptions.parse(new String[]{"--help", "--reset-settings",
                "--settings-file=/tmp/custom.properties"});
        assertTrue(cli.help);
        assertTrue(cli.resetSettings);
        assertEquals(Path.of("/tmp/custom.properties"), cli.settingsFile);
        assertFalse(cli.hasErrors());
    }
}
