package com.learn2playmusic.desktop.exercise;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseCatalog;
import com.learn2playmusic.core.exercise.PrimaVistaGenerator;
import com.learn2playmusic.core.exercise.PrimaVistaLevel;
import com.learn2playmusic.core.exercise.PrimaVistaRange;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void writesAParseableGeneratedExercise() throws Exception {
        Exercise exercise = ExerciseCatalog.find("scales/c-major").orElseThrow();
        Path file = ExerciseStore.write(exercise, TransposingInstrument.BARITONE_SAX, tempDir);

        assertEquals(tempDir.resolve("scales/c-major.xml"), file);
        assertTrue(Files.isRegularFile(file));
        String xml = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(xml.contains("Baritone Saxophone (Eb)"));

        Score score = MusicXmlParser.parse(file.toFile());
        assertEquals("C Major Scale", score.getTitle());
        assertEquals(15, score.getNotes().size());
        assertEquals(4, score.getMeasures().size());
        assertEquals(72.0, score.getTempoBpm(), 0.01);
        assertEquals(-21.0, score.getTransposeSemitones(), 0.01);
        assertEquals("G", score.getNotes().get(4).step);
    }

    @Test
    void rewritingReusesThePathWithTheNewInstrumentTransposition() throws Exception {
        Exercise exercise = ExerciseCatalog.find("scales/c-major").orElseThrow();
        Path first = ExerciseStore.write(exercise, TransposingInstrument.BARITONE_SAX, tempDir);
        Path second = ExerciseStore.write(exercise, TransposingInstrument.ALTO_SAX, tempDir);

        assertEquals(first, second);
        Score alto = MusicXmlParser.parse(second.toFile());
        assertEquals(-9.0, alto.getTransposeSemitones(), 0.01);
        assertEquals(60 - 9, alto.getNotes().get(0).midiNote);
    }

    @Test
    void primaVistaFullRoundIsParseable() throws Exception {
        Exercise full = PrimaVistaGenerator.generate(PrimaVistaLevel.WHOLE,
                new PrimaVistaRange(60, 84), new Random(5));
        Path fullPath = ExerciseStore.write(full, TransposingInstrument.BARITONE_SAX, tempDir);
        assertEquals(tempDir.resolve("prima-vista/whole.xml"), fullPath);
        Score fullScore = MusicXmlParser.parse(fullPath.toFile());
        assertEquals(16, fullScore.getMeasures().size());
        assertEquals(64, fullScore.getNotes().size());
    }

    @Test
    void concertPitchHasNoTransposeBlock() throws Exception {
        Exercise exercise = ExerciseCatalog.find("arpeggios/c-major").orElseThrow();
        Path file = ExerciseStore.write(exercise, TransposingInstrument.CONCERT, tempDir);
        String xml = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(!xml.contains("<transpose>"));
        Score score = MusicXmlParser.parse(file.toFile());
        assertEquals(0.0, score.getTransposeSemitones(), 0.01);
        assertEquals(60, score.getNotes().get(0).midiNote);
    }
}
