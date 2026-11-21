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

        TakeRecorder recorder = new TakeRecorder(new MicInput(), dir, "My Score!");
        assertEquals(4, recorder.nextTakeNumber());
        assertEquals("my-score", TakeRecorder.sanitize("My Score!"));
        assertEquals(dir, recorder.getOutputDir());
    }

    @Test
    void emptyFolderStartsAtTakeOne() throws Exception {
        TakeRecorder recorder = new TakeRecorder(
                new MicInput(), tempDir.resolve("new"), "Flight of the Bumblebee");
        assertEquals(1, recorder.nextTakeNumber());
        assertEquals("flight-of-the-bumblebee",
                TakeRecorder.sanitize("Flight of the Bumblebee"));
        assertEquals("recording", TakeRecorder.sanitize("!!!"));
    }

    @Test
    void encodesWavToMp3() throws Exception {
        Path wav = tempDir.resolve("take.wav");
        Path mp3 = tempDir.resolve("take.mp3");
        writeHalfSecondSine(wav);

        Mp3Converter.encode(wav, mp3);

        assertTrue(Files.size(mp3) > 100, "MP3 should contain encoded frames");
        byte[] header = new byte[2];
        try (var in = Files.newInputStream(mp3)) {
            assertEquals(2, in.read(header));
        }
        assertEquals(0xFF, header[0] & 0xFF, "MPEG frame sync byte");
        assertEquals(0xE0, header[1] & 0xE0, "MPEG frame sync bits");
    }

    @Test
    void trimsLeadingSilenceBeforeEncoding() throws Exception {
        Path wav = tempDir.resolve("trim.wav");
        Path full = tempDir.resolve("full.mp3");
        Path trimmed = tempDir.resolve("trimmed.mp3");
        writeWav(wav, 17640, 17640);  // 0.4 s silence + 0.4 s tone

        Mp3Converter.encode(wav, full);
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
