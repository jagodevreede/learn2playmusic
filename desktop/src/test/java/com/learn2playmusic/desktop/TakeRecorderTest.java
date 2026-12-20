package com.learn2playmusic.desktop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TakeRecorderTest {

    @TempDir
    Path tempDir;

    @Test
    void takeNumbersContinueAfterExistingFiles() throws Exception {
        Path dir = tempDir.resolve("takes");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("my-score-1.mp3"), "old");
        Files.writeString(dir.resolve("my-score-3.mp3"), "old");
        Files.writeString(dir.resolve("another-score-9.mp3"), "old");

        TakeRecorder recorder = new TakeRecorder(new FakeMic(), dir, "My Score!");
        assertEquals("my-score-4.mp3", recorder.startTake());
        recorder.cancelTake();
        assertEquals("my-score", TakeRecorder.sanitize("My Score!"));
        assertEquals(dir, recorder.getOutputDir());
    }

    @Test
    void takeNumbersContinueAfterScoredFiles() throws Exception {
        Path dir = tempDir.resolve("scored-takes");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("my-score-2-score-63.mp3"), "old");
        Files.writeString(dir.resolve("my-score-5-score-0.mp3"), "old");

        TakeRecorder recorder = new TakeRecorder(new FakeMic(), dir, "My Score!");
        assertEquals("my-score-6.mp3", recorder.startTake());
        recorder.cancelTake();
    }

    /** Mic stand-in that stages the take WAV without opening an audio device. */
    private static final class FakeMic extends MicInput {
        private Path wav;

        @Override
        public synchronized void startRecording(Path wavFile) {
            wav = wavFile;
        }

        @Override
        public synchronized Path stopRecording() {
            return wav;
        }
    }

    @Test
    void scoredStopAddsRoundedPointsToTheFileName() throws Exception {
        FakeMic mic = new FakeMic();
        TakeRecorder recorder = new TakeRecorder(mic, tempDir.resolve("scored"), "My Score!");

        recorder.startTake();
        writeWav(mic.wav, 0, 22050);
        Path first = recorder.stopTake();
        assertEquals("my-score-1.mp3", first.getFileName().toString());

        recorder.startTake();
        writeWav(mic.wav, 0, 22050);
        Path second = recorder.stopTake(63.8);
        assertEquals("my-score-2-score-64.mp3", second.getFileName().toString());

        recorder.awaitIdle();
        assertTrue(Files.exists(first), "unscored take should be encoded");
        assertTrue(Files.size(second) > 100, "scored take should be encoded");
    }

    @Test
    void emptyFolderStartsAtTakeOne() throws Exception {
        TakeRecorder recorder = new TakeRecorder(
                new FakeMic(), tempDir.resolve("new"), "Flight of the Bumblebee");
        assertEquals("flight-of-the-bumblebee-1.mp3", recorder.startTake());
        recorder.cancelTake();
        assertEquals("flight-of-the-bumblebee",
                TakeRecorder.sanitize("Flight of the Bumblebee"));
        assertEquals("recording", TakeRecorder.sanitize("!!!"));
    }

    @Test
    void encodesWavToMp3() throws Exception {
        Path wav = tempDir.resolve("take.wav");
        Path mp3 = tempDir.resolve("take.mp3");
        writeHalfSecondSine(wav);

        Mp3Converter.encode(wav, mp3, 0);

        assertTrue(Files.size(mp3) > 100, "MP3 should contain encoded frames");
        byte[] header = new byte[4];
        try (var in = Files.newInputStream(mp3)) {
            assertEquals(4, in.read(header));
        }
        assertEquals(0xFF, header[0] & 0xFF, "MPEG frame sync byte");
        assertEquals(0xE0, header[1] & 0xE0, "MPEG frame sync bits");
        // Audacity 2.4 rejects a first frame with mode-extension bits set
        // unless joint stereo, even though jump3r emits 0b10 there for mono.
        int channelMode = (header[3] & 0xFF) & 0xC0;
        int modeExtension = (header[3] & 0xFF) & 0x30;
        assertTrue(channelMode == 0x40 || modeExtension == 0,
                "first frame must pass Audacity's MP3 frame check, got header byte 3 = "
                        + Integer.toHexString(header[3] & 0xFF));
    }

    @Test
    void trimsLeadingSilenceBeforeEncoding() throws Exception {
        Path wav = tempDir.resolve("trim.wav");
        Path full = tempDir.resolve("full.mp3");
        Path trimmed = tempDir.resolve("trimmed.mp3");
        writeWav(wav, 17640, 17640);  // 0.4 s silence + 0.4 s tone

        Mp3Converter.encode(wav, full, 0);
        Mp3Converter.encode(wav, trimmed, 200_000_000L);  // drop 0.2 s

        assertTrue(Files.size(trimmed) < Files.size(full) - 100,
                "a trimmed take should encode to fewer MP3 frames");
        assertEquals(0xFF, Files.readAllBytes(trimmed)[0] & 0xFF, "MPEG frame sync byte");
    }

    private static void writeWav(Path wav, int silenceFrames, int toneFrames) throws Exception {
        int total = silenceFrames + toneFrames;
        byte[] pcm = new byte[total * 2];
        for (int i = 0; i < toneFrames; i++) {
            short value = (short) (Math.sin(2 * Math.PI * 440 * i / 44100.0) * 12000);
            pcm[2 * (silenceFrames + i)] = (byte) value;
            pcm[2 * (silenceFrames + i) + 1] = (byte) (value >> 8);
        }
        try (AudioInputStream in = new AudioInputStream(
                new ByteArrayInputStream(pcm), Mp3Converter.PCM_FORMAT, total)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, wav.toFile());
        }
    }

    private static void writeHalfSecondSine(Path wav) throws Exception {
        int frames = 22050;
        byte[] pcm = new byte[frames * 2];  // 16-bit mono
        for (int i = 0; i < frames; i++) {
            short value = (short) (Math.sin(2 * Math.PI * 440 * i / 44100.0) * 12000);
            pcm[2 * i] = (byte) value;
            pcm[2 * i + 1] = (byte) (value >> 8);
        }
        try (AudioInputStream in = new AudioInputStream(
                new ByteArrayInputStream(pcm), Mp3Converter.PCM_FORMAT, frames)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, wav.toFile());
        }
    }
}
