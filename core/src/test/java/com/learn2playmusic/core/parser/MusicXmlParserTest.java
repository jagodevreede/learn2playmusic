package com.learn2playmusic.core.parser;

import com.learn2playmusic.core.model.Score;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MusicXmlParserTest {

    @TempDir
    Path tempDir;

    private Score parse(String body) throws Exception {
        Path file = tempDir.resolve("score.xml");
        Files.writeString(file, "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<score-partwise version=\"4.0\">\n" + body + "\n</score-partwise>\n");
        return MusicXmlParser.parse(file.toFile());
    }

    private static final String PART = """
            <defaults><divisions>4</divisions></defaults>
            <part-list><score-part id="P1"><part-name>Sax</part-name></score-part></part-list>
            <part id="P1"><measure number="1">
              <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration><type>quarter</type></note>
            </measure></part>
            """;

    @Test
    void skipsDynamicsOnlySoundAndFindsTempo() throws Exception {
        Score score = parse("""
                <work><work-title>Untitled score</work-title></work>
                <credit><credit-words>Flight Of The Bumblebee</credit-words></credit>
                <direction><sound dynamics="124.44"/></direction>
                <direction>
                  <direction-type><metronome><beat-unit>quarter</beat-unit><per-minute>120</per-minute></metronome></direction-type>
                  <sound tempo="144"/>
                </direction>
                """ + PART);
        assertEquals(144.0, score.getTempoBpm(), 0.01);
        assertEquals("Flight Of The Bumblebee", score.getTitle());
    }

    @Test
    void fallsBackToMetronomeWhenSoundHasNoTempo() throws Exception {
        Score score = parse("""
                <work><work-title>Untitled score</work-title></work>
                <direction>
                  <direction-type><metronome><beat-unit>quarter</beat-unit><per-minute>132</per-minute></metronome></direction-type>
                  <sound dynamics="100"/>
                </direction>
                """ + PART);
        assertEquals(132.0, score.getTempoBpm(), 0.01);
        assertEquals("Untitled", score.getTitle());
    }

    @Test
    void ignoresInvalidTempoValues() throws Exception {
        Score score = parse("""
                <direction><sound tempo="0"/></direction>
                <direction><sound tempo="abc"/></direction>
                <direction><sound tempo="96"/></direction>
                """ + PART);
        assertEquals(96.0, score.getTempoBpm(), 0.01);
    }

    @Test
    void readsVoiceChildElement() throws Exception {
        Score score = parse("""
                <defaults><divisions>4</divisions></defaults>
                <part id="P1"><measure number="1">
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration>
                    <voice>2</voice><type>quarter</type></note>
                </measure></part>
                """);
        assertEquals(2, score.getNotes().get(0).voice);
    }

    @Test
    void parsesUppercaseMxlAndFallsBackToAnXmlEntry() throws Exception {
        Path file = tempDir.resolve("score.MXL");
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<score-partwise version=\"4.0\">\n" + PART + "\n</score-partwise>\n";
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("score/main.xml"));
            zip.write(xml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        Score score = MusicXmlParser.parse(file.toFile());

        assertEquals(1, score.getNotes().size());
        assertEquals(60, score.getNotes().get(0).midiNote);
    }
}
