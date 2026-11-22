package com.learn2playmusic.core;

import com.learn2playmusic.core.audio.FilePitchDetector;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoreResult;
import com.learn2playmusic.core.scoring.ScoringEngine;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

/**
 * End-to-end tests of the offline scoring pipeline: load a real MusicXML piece,
 * run YIN pitch detection over a real recording, align the detections to the
 * score and calculate the {@link ScoreResult}.
 *
 * <p>Each test is parameterized over the fixture pairs in {@link #pieces()}:
 * same assertions, different MusicXML + MP3 input and different expected result.
 *
 * <p><b>About the maximum score:</b> {@link ScoringEngine#maxScore(Difficulty, int)}
 * scales an absolute per-difficulty cap (Easy 500 / Medium 750 / Hard 1000)
 * by {@code min(1, noteCount / 100)}, so a short exercise cannot earn the full
 * 1000. The streak multiplier only decides how close a performance gets to
 * that cap — it is reached only when every note is correct with an unbroken
 * streak. A 16-note piece therefore caps at 80 / 120 / 160.
 */
class MusicPieceScoringIntegrationTest {

    private static final String BACH = "the b on sax.mxl";
    private static final String BumblebeeMxl =
            "flight-of-the-bumblebee-nikolai-rimsky-korsakov-saxophone-Baritone_Saxophone_first_part.mxl";
    private static final String PompMxl = "Pomp and Circumstance no1.mxl";

    /**
     * One MusicXML + MP3 pair with its expected values. {@code perfect} means
     * every note is right and Easy reaches the cap; otherwise {@code minEasyScore}
     * is the floor a correct decode of the fixture must clear (a real take can
     * still have an occasional YIN octave error).
     */
    private record PieceCase(String mxl, String mp3, int noteCount, double tempo,
                             double transpose, double minEasyScore, boolean perfect) { }

    @TempDir
    Path tempDir;

    static Stream<Arguments> pieces() {
        return Stream.of(
                Arguments.of(new PieceCase(BACH, "the b on sax.mp3", 16, 80.0, -21.0, 80.0, true)),
                Arguments.of(new PieceCase(BumblebeeMxl,
                        "flight-of-the-bumblebee-nikolai-rimsky-korsakov-saxophone-Baritone_Saxophone_first_part.mp3",
                        128, 144.0, -21.0, 500.0, true)),
                // A direct export of the score: all 41 pitched notes are right
                // and the 4 rests are observed as silence, so it reaches the cap.
                Arguments.of(new PieceCase(PompMxl, "Pomp and Circumstance no1.mp3",
                        45, 120.0, -21.0, 225.0, true)));
    }

    private static File fixture(String name) throws Exception {
        URL url = MusicPieceScoringIntegrationTest.class.getResource("/" + name);
        assertThat(url).as("missing test fixture: %s", name).isNotNull();
        return new File(url.toURI());
    }

    /**
     * Decode an MP3 fixture into a mono PCM WAV in the temp dir.
     *
     * <p>Fixtures are MPEG-1/2 Layer III (44.1 kHz mono or 24 kHz stereo),
     * 64 kbps, decodable by the mp3spi test dependency. TarsosDSP cannot read
     * MP3 directly (variable frame size) nor interleaved stereo as mono, so the
     * MP3 is decoded to PCM at its native sample rate and any channels are
     * down-mixed to one before the WAV is written.
     */
    private File decodedRecording(String mp3Name) throws Exception {
        try (AudioInputStream mp3Stream = AudioSystem.getAudioInputStream(fixture(mp3Name))) {
            AudioFormat source = mp3Stream.getFormat();
            int channels = source.getChannels();
            AudioFormat pcmFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                    source.getSampleRate(), 16, channels, channels * 2,
                    source.getSampleRate(), false);
            byte[] pcm;
            try (AudioInputStream decoded = AudioSystem.getAudioInputStream(pcmFormat, mp3Stream)) {
                pcm = decoded.readAllBytes();
            }

            int frames = pcm.length / (channels * 2);
            byte[] mono = new byte[frames * 2];
            for (int f = 0; f < frames; f++) {
                int sum = 0;
                for (int c = 0; c < channels; c++) {
                    int i = (f * channels + c) * 2;
                    sum += (short) (((pcm[i + 1] & 0xFF) << 8) | (pcm[i] & 0xFF));
                }
                short value = (short) (sum / channels);
                mono[f * 2] = (byte) (value & 0xFF);
                mono[f * 2 + 1] = (byte) ((value >> 8) & 0xFF);
            }

            AudioFormat monoFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                    source.getSampleRate(), 16, 1, 2, source.getSampleRate(), false);
            File wav = tempDir.resolve("recording.wav").toFile();
            try (InputStream in = new ByteArrayInputStream(mono);
                 AudioInputStream wavStream = new AudioInputStream(in, monoFormat, frames)) {
                AudioSystem.write(wavStream, AudioFileFormat.Type.WAVE, wav);
            }
            return wav;
        }
    }

    /** "Start" the piece: parse the MusicXML score and verify it loaded correctly. */
    private static Score loadPiece(PieceCase pieceCase) throws Exception {
        Score score = MusicXmlParser.parse(fixture(pieceCase.mxl()));
        assertThat(score.getNotes()).as("%s note count", pieceCase.mxl()).hasSize(pieceCase.noteCount());
        assertThat(score.getTempoBpm()).as("%s tempo", pieceCase.mxl())
                .isEqualTo(pieceCase.tempo(), offset(0.01));
        assertThat(score.getTransposeSemitones()).as("%s transpose", pieceCase.mxl())
                .isEqualTo(pieceCase.transpose(), offset(0.01));
        return score;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pieces")
    void recordingScoresAsExpected(PieceCase pieceCase) throws Exception {
        Score score = loadPiece(pieceCase);
        double cap = ScoringEngine.maxScore(Difficulty.EASY, score.getNotes().size());
        ScoreResult result = FilePitchDetector.scoreAudio(decodedRecording(pieceCase.mp3()), score, Difficulty.EASY);

        System.out.printf("%s: final %.1f / %.0f, streak %d/%d%n",
                pieceCase.mxl(), result.finalScore, cap, result.streakLength, score.getNotes().size());

        assertThat(result.maxPossibleScore).isEqualTo(cap, offset(0.01));
        assertThat(result.finalScore).as("decoded recording score")
                .isGreaterThan(pieceCase.minEasyScore() - 0.01) // allow float rounding at the cap
                .isLessThanOrEqualTo(cap);
        if (pieceCase.perfect()) {
            assertThat(result.finalScore).isEqualTo(cap, offset(0.01));
            assertThat(result.streakLength).isEqualTo(score.getNotes().size());
            assertThat(result.hadStreak).isTrue();
            for (int i = 0; i < result.notes.length; i++) {
                assertThat(result.notes[i].wasCorrect).as("note %d", i).isTrue();
            }
        } else {
            assertThat(result.streakLength).as("a long take should keep a streak going").isPositive();
            assertThat(result.notes).as("nearly every note should be right")
                    .filteredOn(note -> note.wasCorrect)
                    .hasSizeGreaterThan((int) (result.notes.length * 0.9));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pieces")
    void wrongNoteLowersScore(PieceCase pieceCase) throws Exception {
        Score score = loadPiece(pieceCase);
        File wav = decodedRecording(pieceCase.mp3());
        ScoreResult baseline = FilePitchDetector.scoreAudio(wav, score, Difficulty.EASY);

        var detections = FilePitchDetector.detect(wav);
        int[][] aligned = FilePitchDetector.alignToScore(detections, score);

        // Corrupt a note that the baseline got right; a semitone is 100 cents,
        // outside Easy's ±50 ¢ acceptance window.
        int wrongIndex = -1;
        for (int i = 0; i < baseline.notes.length; i++) {
            if (baseline.notes[i].wasCorrect) { wrongIndex = i; break; }
        }
        assertThat(wrongIndex).as("baseline must contain a correct note").isNotNegative();
        aligned[wrongIndex][1] += 1;

        ScoreResult result = ScoringEngine.evaluatePerformance(score, aligned, Difficulty.EASY);

        assertThat(result.notes[wrongIndex].wasCorrect).as("the altered note").isFalse();
        assertThat(result.finalScore).as("a wrong note must cost points")
                .isLessThan(baseline.finalScore);
        assertThat(result.streakLength).as("the streak cannot grow past the baseline")
                .isLessThanOrEqualTo(baseline.streakLength);
    }

    /** All .mxl fixtures are discovered automatically; known ones also get exact caps. */
    static Stream<Arguments> allMxlPieces() throws Exception {
        Path resourcesDir = Paths.get(fixture(BACH).getParent());
        List<PieceCase> known = pieces().map(a -> (PieceCase) a.get()[0]).toList();
        try (Stream<Path> files = Files.list(resourcesDir)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".mxl"))
                    .sorted()
                    .map(p -> {
                        String name = p.getFileName().toString();
                        PieceCase match = known.stream()
                                .filter(c -> c.mxl().equals(name)).findFirst().orElse(null);
                        return Arguments.of(name, match == null ? null : match.noteCount());
                    })
                    .toList().stream();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("allMxlPieces")
    void maxScoresForEveryMxlFixture(String name, Integer expectedNoteCount) throws Exception {
        Score score = MusicXmlParser.parse(fixture(name));
        int noteCount = score.getNotes().size();
        double easy = ScoringEngine.maxScore(Difficulty.EASY, noteCount);
        double medium = ScoringEngine.maxScore(Difficulty.MEDIUM, noteCount);
        double hard = ScoringEngine.maxScore(Difficulty.HARD, noteCount);

        System.out.printf("%s: %d notes, %.0f bpm -> max Easy %.0f / Medium %.0f / Hard %.0f%n",
                name, noteCount, score.getTempoBpm(), easy, medium, hard);

        SoftAssertions softly = new SoftAssertions();
        softly.assertThat(noteCount).as("%s note count", name).isPositive();
        if (expectedNoteCount != null) {
            softly.assertThat(noteCount).as("%s note count", name).isEqualTo(expectedNoteCount);
            softly.assertThat(easy).as("%s Easy max", name).isEqualTo(500.0 * Math.min(1.0, noteCount / 100.0), offset(0.01));
            softly.assertThat(medium).as("%s Medium max", name).isEqualTo(750.0 * Math.min(1.0, noteCount / 100.0), offset(0.01));
            softly.assertThat(hard).as("%s Hard max", name).isEqualTo(1000.0 * Math.min(1.0, noteCount / 100.0), offset(0.01));
        } else {
            softly.assertThat(easy).as("%s Easy max", name).isPositive();
            softly.assertThat(medium).as("%s Medium max", name).isGreaterThanOrEqualTo(easy);
            softly.assertThat(hard).as("%s Hard max", name).isGreaterThanOrEqualTo(medium);
        }
        softly.assertAll();
    }
}
