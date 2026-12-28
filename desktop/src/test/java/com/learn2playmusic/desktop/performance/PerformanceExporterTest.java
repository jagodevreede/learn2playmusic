package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.desktop.audio.Mp3Converter;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceExporterTest {

    @TempDir
    Path tempDir;

    @Test
    void exportsMp3AndMusicXmlAndNeverOverwrites() throws Exception {
        Path dir = tempDir.resolve("exports");
        Path wav = tempDir.resolve("run.wav");
        writeWav(wav, 0, 22050);
        String xml = "<?xml version=\"1.0\"?><score-partwise version=\"4.0\"/>";

        PerformanceExporter.Result first =
                PerformanceExporter.exportFiles(dir, "My Score!", xml, wav, 0);
        assertEquals(List.of("my-score.mp3", "my-score.xml"), names(first));
        assertTrue(Files.size(dir.resolve("my-score.mp3")) > 100);
        assertEquals(xml, Files.readString(dir.resolve("my-score.xml"), StandardCharsets.UTF_8));
        byte[] firstMp3 = Files.readAllBytes(dir.resolve("my-score.mp3"));

        PerformanceExporter.Result second =
                PerformanceExporter.exportFiles(dir, "My Score!", xml, wav, 0);
        assertEquals(List.of("my-score-2.mp3", "my-score-2.xml"), names(second));
        assertArrayEquals(firstMp3, Files.readAllBytes(dir.resolve("my-score.mp3")),
                "an existing export must stay untouched");
    }

    @Test
    void exportsXmlOnlyWhenAudioWasNotCaptured() throws Exception {
        Path dir = tempDir.resolve("xml-only");
        String xml = "<score-partwise/>";
        PerformanceExporter.Result result =
                PerformanceExporter.exportFiles(dir, "Prima Vista", xml, null, 0);
        assertEquals(List.of("prima-vista.xml"), names(result));
        assertEquals(xml, Files.readString(dir.resolve("prima-vista.xml"), StandardCharsets.UTF_8));
    }

    @Test
    void exportsMp3OnlyForNonPrimaVistaRuns() throws Exception {
        Path dir = tempDir.resolve("mp3-only");
        Path wav = tempDir.resolve("run.wav");
        writeWav(wav, 0, 22050);
        PerformanceExporter.Result result =
                PerformanceExporter.exportFiles(dir, "Scale", null, wav, 0);
        assertEquals(List.of("scale.mp3"), names(result));
        assertTrue(Files.size(dir.resolve("scale.mp3")) > 100);
    }

    @Test
    void rejectsExportWhenNothingIsAvailable() {
        assertThrows(IllegalStateException.class,
                () -> PerformanceExporter.exportFiles(tempDir.resolve("none"),
                        "Empty", null, null, 0));
    }

    @Test
    void mp3UsesAudacityCompatibleFirstFrame() throws Exception {
        Path dir = tempDir.resolve("header");
        Path wav = tempDir.resolve("run.wav");
        writeWav(wav, 0, 22050);
        PerformanceExporter.exportFiles(dir, "Header", null, wav, 0);

        byte[] header = new byte[4];
        try (var in = Files.newInputStream(dir.resolve("header.mp3"))) {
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

    @Test
    void sanitizesFileNames() {
        assertEquals("my-score", PerformanceExporter.sanitize("My Score!"));
        assertEquals("recording", PerformanceExporter.sanitize("!!!"));
        assertEquals("recording", PerformanceExporter.sanitize(null));
    }

    private static List<String> names(PerformanceExporter.Result result) {
        return result.files().stream().map(path -> path.getFileName().toString()).toList();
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
}
