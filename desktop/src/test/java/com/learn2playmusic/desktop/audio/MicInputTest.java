package com.learn2playmusic.desktop.audio;

import be.tarsos.dsp.AudioEvent;
import be.tarsos.dsp.io.TarsosDSPAudioFormat;
import be.tarsos.dsp.pitch.PitchDetectionResult;
import be.tarsos.dsp.pitch.Yin;
import com.learn2playmusic.desktop.settings.SessionSettings;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class MicInputTest {

    @TempDir
    Path tempDir;

    private static AudioEvent event(float[] samples, int overlap) {
        AudioEvent event = new AudioEvent(
                new TarsosDSPAudioFormat(44100, 16, 1, true, true));
        event.setFloatBuffer(samples);
        event.setOverlap(overlap);
        return event;
    }

    @Test
    void pitchDurationGateReleasesOnlyAfterFiftyMillisecondsOfStablePitch() {
        MicInput.PitchDurationGate gate = new MicInput.PitchDurationGate();
        long fiftyMs = SessionSettings.NOTE_START_DEFAULT_MS * 1_000_000L;

        for (long timestampMs : new long[]{0, 12, 24, 36}) {
            assertTrue(gate.accept(440.0, 0.95, timestampMs * 1_000_000L).isEmpty());
        }

        List<MicInput.PitchDurationGate.PitchSample> released = gate.accept(
                440.0, 0.95, fiftyMs);
        assertEquals(5, released.size());
        assertEquals(0, released.get(0).timestampNs());
        assertEquals(fiftyMs, released.get(4).timestampNs());

        List<MicInput.PitchDurationGate.PitchSample> next = gate.accept(
                440.0, 0.95, 62_000_000L);
        assertEquals(1, next.size());
        assertEquals(62_000_000L, next.get(0).timestampNs());
    }

    @Test
    void pitchDurationGateUsesConfiguredMinimumDuration() {
        MicInput.PitchDurationGate gate = new MicInput.PitchDurationGate();
        gate.setMinDurationMs(20);
        assertTrue(gate.accept(440.0, 0.95, 0).isEmpty());
        List<MicInput.PitchDurationGate.PitchSample> fast = gate.accept(
                440.0, 0.95, 20_000_000L);
        assertEquals(2, fast.size());
        assertEquals(0, fast.get(0).timestampNs());

        gate.reset();
        gate.setMinDurationMs(250);
        for (long timestampMs : new long[]{0, 50, 100, 150, 200, 249}) {
            assertTrue(gate.accept(440.0, 0.95, timestampMs * 1_000_000L).isEmpty());
        }
        List<MicInput.PitchDurationGate.PitchSample> slow = gate.accept(
                440.0, 0.95, 250_000_000L);
        assertEquals(7, slow.size());
        assertEquals(0, slow.get(0).timestampNs());
    }

    @Test
    void unpitchedFrameRestartsTheMinimumDurationWindow() {
        MicInput.PitchDurationGate gate = new MicInput.PitchDurationGate();
        for (long timestampMs : new long[]{0, 12, 24}) {
            assertTrue(gate.accept(440.0, 0.95, timestampMs * 1_000_000L).isEmpty());
        }

        gate.onUnpitchedFrame();

        for (long timestampMs : new long[]{36, 48, 60, 72}) {
            assertTrue(gate.accept(440.0, 0.95, timestampMs * 1_000_000L).isEmpty());
        }
        List<MicInput.PitchDurationGate.PitchSample> released = gate.accept(
                440.0, 0.95, 86_000_000L);
        assertEquals(5, released.size());
        assertEquals(36_000_000L, released.get(0).timestampNs());
    }

    @Test
    void gainProcessorScalesSamplesAndReportsLevel() {
        List<MicInput.Level> levels = new ArrayList<>();
        MicInput.GainLevelProcessor processor = new MicInput.GainLevelProcessor(levels::add);
        processor.setGainDb(-20.0 * Math.log10(2.0)); // halve the signal

        float[] samples = {0.4f, -0.2f, 0.1f};
        assertTrue(processor.process(event(samples, 0)));

        double expectedPeak = -20.0 * Math.log10(5.0); // halving doubles the peak
        assertEquals(expectedPeak, levels.get(0).peakDbfs(), 1e-3);
        assertEquals(1, levels.size());
        assertFalse(levels.get(0).inputClipping());
    }

    @Test
    void gainProcessorFlagsRawClippingBeforeGain() {
        List<MicInput.Level> levels = new ArrayList<>();
        MicInput.GainLevelProcessor processor = new MicInput.GainLevelProcessor(levels::add);
        processor.setGainDb(-12); // turning it down must not hide the clipping

        processor.process(event(new float[]{1.0f, -0.5f}, 0));

        assertTrue(levels.get(0).inputClipping());
        assertEquals(-12.0, levels.get(0).peakDbfs(), 1e-3);
    }

    @Test
    void yinDetectsLowBaritoneRegisterWithMicInputBufferSize() {
        // Lowest written notes on baritone sax sound 65-92 Hz (A3-F4).
        for (float hz : new float[]{65.4f, 73.4f, 77.8f, 82.4f, 87.3f, 92.5f}) {
            float[] samples = new float[MicInput.BUFFER_SIZE];
            for (int i = 0; i < samples.length; i++) {
                samples[i] = (float) (0.1 * Math.sin(2.0 * Math.PI * hz * i / MicInput.SAMPLE_RATE));
            }
            PitchDetectionResult result =
                    new Yin(MicInput.SAMPLE_RATE, MicInput.BUFFER_SIZE).getPitch(samples);
            assertTrue(result.isPitched(), "YIN should detect " + hz + " Hz");
            assertEquals(hz, result.getPitch(), 1.0f, "YIN pitch for " + hz + " Hz");
        }
    }

    @Test
    void pitchFrameMustPassNoteCutoffRangeAndPitchChecks() {
        MicInput mic = new MicInput();
        mic.setSelectedInstrument(TransposingInstrument.BARITONE_SAX);
        mic.setNoteCutoffDb(-30.0);

        PitchDetectionResult result = new PitchDetectionResult();
        result.setPitched(true);
        result.setPitch(146.83f);  // sounding D3, inside baritone range
        result.setProbability(0.95f);

        assertTrue(mic.acceptsPitch(result, -30.0), "exactly at cutoff is accepted");
        assertTrue(mic.acceptsPitch(result, -20.0));
        assertFalse(mic.acceptsPitch(result, -30.1), "below cutoff is ignored");

        mic.setNoteCutoffDb(-20.0);
        assertFalse(mic.acceptsPitch(result, -25.0), "dragged cutoff takes effect");
        assertTrue(mic.acceptsPitch(result, -19.5));

        result.setPitched(false);
        assertFalse(mic.acceptsPitch(result, -10.0), "unpitched frame is ignored");

        result.setPitched(true);
        result.setPitch(60.0f);  // below baritone low A (written), out of range
        assertFalse(mic.acceptsPitch(result, -10.0), "out-of-range pitch is ignored");
    }

    @Test
    void noteCutoffSetterClampsToSupportedRange() {
        MicInput mic = new MicInput();
        assertEquals(SessionSettings.NOTE_CUTOFF_DEFAULT_DB, mic.getNoteCutoffDb());
        mic.setNoteCutoffDb(-34.5);
        assertEquals(-34.5, mic.getNoteCutoffDb());
        mic.setNoteCutoffDb(-100.0);
        assertEquals(SessionSettings.NOTE_CUTOFF_MIN_DB, mic.getNoteCutoffDb());
        mic.setNoteCutoffDb(12.0);
        assertEquals(SessionSettings.NOTE_CUTOFF_MAX_DB, mic.getNoteCutoffDb());
        mic.setNoteCutoffDb(Double.NaN);
        assertEquals(SessionSettings.NOTE_CUTOFF_DEFAULT_DB, mic.getNoteCutoffDb());
    }

    @Test
    void noteStartSetterClampsToSupportedRange() {
        MicInput mic = new MicInput();
        assertEquals(SessionSettings.NOTE_START_DEFAULT_MS, mic.getNoteStartMs());
        mic.setNoteStartMs(80);
        assertEquals(80, mic.getNoteStartMs());
        mic.setNoteStartMs(5);
        assertEquals(SessionSettings.NOTE_START_MIN_MS, mic.getNoteStartMs());
        mic.setNoteStartMs(900);
        assertEquals(SessionSettings.NOTE_START_MAX_MS, mic.getNoteStartMs());
    }

    @Test
    void gainProcessorSkipsOverlappedHeadSamples() {
        List<MicInput.Level> levels = new ArrayList<>();
        MicInput.GainLevelProcessor processor = new MicInput.GainLevelProcessor(levels::add);
        processor.setGainDb(-20.0 * Math.log10(2.0)); // halve the signal

        // First two samples are the overlap with the previous event (already
        // gained then) — including a clipped value that must not re-trigger.
        float[] samples = {1.0f, 1.0f, 0.4f, -0.2f};
        assertTrue(processor.process(event(samples, 2)));

        assertEquals(1.0f, samples[0], 1e-6);
        assertEquals(1.0f, samples[1], 1e-6);
        assertEquals(0.2f, samples[2], 1e-6);
        assertEquals(-0.1f, samples[3], 1e-6);
        assertEquals(20.0 * Math.log10(0.2), levels.get(0).peakDbfs(), 1e-3);
        assertFalse(levels.get(0).inputClipping());
    }

    @Test
    void gainConversionClampsToTheSliderRange() {
        assertEquals(Math.pow(10.0, SessionSettings.MIC_GAIN_MAX_DB / 20.0),
                MicInput.gainDbToLinear(99), 1e-9);
        assertEquals(Math.pow(10.0, SessionSettings.MIC_GAIN_MIN_DB / 20.0),
                MicInput.gainDbToLinear(-99), 1e-9);
        assertEquals(-96.0, MicInput.linearToDbfs(0.0));
        assertEquals(0.0, MicInput.linearToDbfs(1.0), 1e-9);
    }

    @Test
    void recordingWritesLittleEndianSamplesSkippingOverlap() throws Exception {
        Path wav = tempDir.resolve("take.wav");
        MicInput.RecordingProcessor recorder = new MicInput.RecordingProcessor(wav);

        float[] samples = {0.9f, -0.9f, -0.5f, 0.25f, 0.0f};
        assertTrue(recorder.process(event(samples, 2)));
        recorder.processingFinished();

        try (AudioInputStream in = AudioSystem.getAudioInputStream(wav.toFile())) {
            AudioFormat format = in.getFormat();
            assertEquals(44100.0f, format.getSampleRate());
            assertEquals(16, format.getSampleSizeInBits());
            assertFalse(format.isBigEndian());
            byte[] pcm = in.readAllBytes();
            assertEquals(6, pcm.length);
            assertEquals(-16383, (short) ((pcm[1] << 8) | (pcm[0] & 0xFF)));
            assertEquals(8192, (short) ((pcm[3] << 8) | (pcm[2] & 0xFF)));
            assertEquals(0, (short) ((pcm[5] << 8) | (pcm[4] & 0xFF)));
        }
    }
}
