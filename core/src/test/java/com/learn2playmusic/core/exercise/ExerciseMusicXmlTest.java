package com.learn2playmusic.core.exercise;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseMusicXmlTest {

    @TempDir
    Path tempDir;

    /**
     * SHA-256 prefix of the note sequence of each original exercise, computed
     * before the checked-in .mxl files were retired. Format per measure:
     * {@code step alter octave:ticks}, joined with spaces and newlines.
     */
    private static final Map<String, String> ORIGINAL_FINGERPRINTS = new LinkedHashMap<>();

    static {
        ORIGINAL_FINGERPRINTS.put("chromatic/one-octave", "ea47d2fb54fc59b6");
        ORIGINAL_FINGERPRINTS.put("chromatic/two-octaves", "7dfab20d59de6f57");
        ORIGINAL_FINGERPRINTS.put("scales/c-major", "dcf2a005b9a60d37");
        ORIGINAL_FINGERPRINTS.put("scales/g-major", "e960ab66a2d01c92");
        ORIGINAL_FINGERPRINTS.put("scales/d-major", "18aa483eacce442f");
        ORIGINAL_FINGERPRINTS.put("scales/f-major", "0087e169393e12a1");
        ORIGINAL_FINGERPRINTS.put("scales/bb-major", "3a1b1e87fefa3a2b");
        ORIGINAL_FINGERPRINTS.put("scales/a-natural-minor", "47ec7bf84a901c50");
        ORIGINAL_FINGERPRINTS.put("scales/d-natural-minor", "511a42404dca5961");
        ORIGINAL_FINGERPRINTS.put("scales/c-major-two-octaves", "0feca5d5c61200e3");
        ORIGINAL_FINGERPRINTS.put("arpeggios/c-major", "ed9678b484bd3a6f");
        ORIGINAL_FINGERPRINTS.put("arpeggios/a-minor", "94d65eea419260c7");
        ORIGINAL_FINGERPRINTS.put("octave-jumps/c", "478c9e285181a147");
        ORIGINAL_FINGERPRINTS.put("octave-jumps/c-scale", "4d9b94c8a635f770");
        ORIGINAL_FINGERPRINTS.put("octave-jumps/chromatic", "1596d0d51daa2265");
    }

    @Test
    void everyGeneratedExerciseReproducesItsOriginalNotes() throws Exception {
        assertEquals(ORIGINAL_FINGERPRINTS.size(), ExerciseCatalog.allExercises().size());
        for (Exercise exercise : ExerciseCatalog.allExercises()) {
            Score score = parseGenerated(exercise, 0);
            assertEquals(ORIGINAL_FINGERPRINTS.get(exercise.id()), fingerprint(score),
                    "note sequence changed for " + exercise.id());
            assertEquals(exercise.title(), score.getTitle());
            assertEquals(exercise.tempoBpm(), score.getTempoBpm(), 0.01);
            assertEquals(exercise.barCount(), score.getMeasures().size());
            for (var measure : score.getMeasures()) {
                int ticks = measure.getNotes().stream().mapToInt(n -> n.durationTicks).sum();
                assertEquals(16, ticks, "bar should fill 4/4 in " + exercise.id());
            }
        }
    }

    @Test
    void accidentalSpellingMatchesTheScaleOrChromaticDirection() throws Exception {
        String gMajor = ExerciseMusicXml.write(find("scales/g-major"), 0);
        assertTrue(gMajor.contains("<fifths>1</fifths>"));
        // F# is in the key signature, so it is engraved without a separate accidental.
        assertTrue(gMajor.contains("<step>F</step>\n          <alter>1</alter>"));
        assertFalse(gMajor.contains("<accidental>sharp</accidental>"));

        String chromatic = ExerciseMusicXml.write(find("chromatic/one-octave"), 0);
        assertTrue(chromatic.contains("<step>A</step>\n          <alter>1</alter>"));
        assertTrue(chromatic.contains("<step>D</step>\n          <alter>-1</alter>"));
        assertTrue(chromatic.contains("<accidental>sharp</accidental>"));
        assertTrue(chromatic.contains("<accidental>flat</accidental>"));
        assertFalse(chromatic.contains("<accidental>natural</accidental>"));
    }

    @Test
    void windowWriterCanOmitTempoAndFinalBarline() throws Exception {
        Exercise exercise = find("scales/c-major");
        String xml = ExerciseMusicXml.write(exercise, 0, "Test", false, false);
        assertFalse(xml.contains("<metronome"));
        assertFalse(xml.contains("light-heavy"));
        Score score = writeAndParse(xml);
        assertEquals(exercise.noteCount(), score.getNotes().size());
        assertEquals(exercise.barCount(), score.getMeasures().size());
    }

    @Test
    void transpositionIsSplitIntoChromaticAndOctaveChanges() throws Exception {
        Exercise exercise = find("scales/c-major");
        for (int[] expected : new int[][] {
                { 0, 0, 0 }, { 2, -2, 0 }, { 9, -9, 0 },
                { 14, -2, -1 }, { 21, -9, -1 } }) {
            int semitonesDown = expected[0];
            int chromatic = expected[1];
            int octaveChange = expected[2];
            String xml = ExerciseMusicXml.write(exercise, semitonesDown, "Test Instrument");
            if (semitonesDown == 0) {
                assertFalse(xml.contains("<transpose>"));
            } else {
                assertTrue(xml.contains("<chromatic>" + chromatic + "</chromatic>"));
                assertTrue(xml.contains("<octave-change>" + octaveChange + "</octave-change>"));
            }
            Score score = writeAndParse(xml);
            assertEquals(-semitonesDown, score.getTransposeSemitones(), 0.01);
            Note first = score.getNotes().get(0);
            assertEquals(60 - semitonesDown, first.midiNote);
            assertEquals("C", first.step);
        }
    }

    private Exercise find(String id) {
        return ExerciseCatalog.find(id).orElseThrow();
    }

    private Score parseGenerated(Exercise exercise, int semitonesDown) throws Exception {
        return writeAndParse(ExerciseMusicXml.write(exercise, semitonesDown));
    }

    private Score writeAndParse(String xml) throws Exception {
        Path file = Files.createTempFile(tempDir, "exercise-", ".xml");
        Files.writeString(file, xml, StandardCharsets.UTF_8);
        return MusicXmlParser.parse(file.toFile());
    }

    private static String fingerprint(Score score) throws Exception {
        List<String> measures = new ArrayList<>();
        for (var measure : score.getMeasures()) {
            List<String> tokens = new ArrayList<>();
            for (Note note : measure.getNotes()) {
                tokens.add(note.step + String.format("%+d", note.alter) + note.octave
                        + ":" + note.durationTicks);
            }
            measures.add(String.join(" ", tokens));
        }
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(String.join("\n", measures).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash).substring(0, 16);
    }
}
