package com.learn2playmusic.core;

import com.learn2playmusic.core.audio.FilePitchDetector;
import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.scoring.ScoreResult;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end test: synthesize an audio file (WAV and MP3) that plays two known
 * notes at the right times, run {@link FilePitchDetector} over it, and check the
 * resulting {@link ScoreResult} is a perfect score.
 */
public class FilePitchScoringTest {

    private static final int SAMPLE_RATE = 44100;
    private static final double BPM = 60.0;

    private static Score buildScore() {
        List<Note> notes = new ArrayList<>();
        notes.add(new Note(60, 261.626, 0, 4, false, 1, "quarter", "C", 0, 4));
        notes.add(new Note(62, 293.665, 4, 8, false, 1, "quarter", "D", 0, 4));
        List<Measure> measures = new ArrayList<>();
        measures.add(new Measure(1, notes));
        return new Score(4, measures, notes, BPM, "TestScore");
    }

    /** Synthesize a WAV: C4 for 1s, D4 for 1s, 0.5s silence. */
    private static File synthWav(File out) throws Exception {
        int totalMs = 2500;
        int n = SAMPLE_RATE * totalMs / 1000;
        byte[] pcm = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double env = Math.min(1.0, t * 20.0) * Math.min(1.0, (2.5 - t) * 20.0);
            double freq = t < 1.0 ? 261.626 : (t < 2.0 ? 293.665 : 0.0);
            double s = 0.5 * Math.sin(2 * Math.PI * freq * t) * env;
            short v = (short) (Math.max(-1.0, Math.min(1.0, s)) * Short.MAX_VALUE);
            pcm[i * 2] = (byte) (v & 0xFF);
            pcm[i * 2 + 1] = (byte) ((v >> 8) & 0xFF);
        }
        AudioFormat fmt = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, n);
        AudioSystem.write(ais, javax.sound.sampled.AudioFileFormat.Type.WAVE, out);
        ais.close();
        return out;
    }

    @Test
    void wavScoreProducesFullScore(@TempDir Path tempDir) throws Exception {
        Score score = buildScore();
        File wav = synthWav(tempDir.resolve("piece.wav").toFile());

        List<FilePitchDetector.Detection> detections = FilePitchDetector.detect(wav);
        System.out.println("WAV detections: " + detections.size());
        for (FilePitchDetector.Detection d : detections) System.out.println("  " + d);

        ScoreResult result = FilePitchDetector.scoreAudio(wav, score);
        System.out.println("WAV result: " + result);
        assertEquals(1000.0, result.finalScore, 0.01);
        assertEquals(2, result.streakLength);
        assertTrue(result.hadStreak);
    }

    @Test
    void mp3ScoreProducesFullScore(@TempDir Path tempDir) throws Exception {
        Score score = buildScore();
        File wav = synthWav(tempDir.resolve("piece.wav").toFile());
        File mp3 = tempDir.resolve("piece.mp3").toFile();

        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error",
                "-i", wav.getAbsolutePath(),
                "-codec:a", "libmp3lame", "-b:a", "128k",
                mp3.getAbsolutePath()).start();
        int code = p.waitFor();
        assertTrue(code == 0, "ffmpeg mp3 encode failed: " + code);

        List<FilePitchDetector.Detection> detections = FilePitchDetector.detect(mp3);
        System.out.println("MP3 detections: " + detections.size());
        for (FilePitchDetector.Detection d : detections) System.out.println("  " + d);

        ScoreResult result = FilePitchDetector.scoreAudio(mp3, score);
        System.out.println("MP3 result: " + result);
        assertEquals(1000.0, result.finalScore, 0.01);
        assertEquals(2, result.streakLength);
        assertTrue(result.hadStreak);
    }
}
