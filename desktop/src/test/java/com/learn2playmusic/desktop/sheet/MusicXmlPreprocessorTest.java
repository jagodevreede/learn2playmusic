package com.learn2playmusic.desktop.sheet;

import com.learn2playmusic.core.parser.MusicXmlLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MusicXmlPreprocessorTest {

    @TempDir
    Path tempDir;

    @Test
    void addsMetronomeAtStartWhenAllegroOnlyAppearsLater() throws Exception {
        Path source = writeScore("""
                <measure number="1">
                  <attributes><divisions>4</divisions></attributes>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
                <measure number="2">
                  <direction><direction-type><words>Allegro</words></direction-type></direction>
                </measure>
                """);
        Document doc = prepareAndParse(source);

        assertEquals(1, doc.getElementsByTagName("metronome").getLength());
        Node firstMeasure = doc.getElementsByTagName("measure").item(0);
        assertNotNull(MusicXmlLoader.findFirstElement(firstMeasure, "metronome"));
        Node words = MusicXmlLoader.findFirstElement(doc, "words");
        assertEquals("Allegro", words.getTextContent());
    }

    @Test
    void mergesMetronomeIntoFirstMeasureTempoWords() throws Exception {
        Path source = writeScore("""
                <measure number="1">
                  <attributes><divisions>4</divisions></attributes>
                  <direction><direction-type><words>Allegro molto</words></direction-type></direction>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>4</duration></note>
                </measure>
                """);
        Document doc = prepareAndParse(source);

        assertEquals(0, doc.getElementsByTagName("metronome").getLength());
        Node words = MusicXmlLoader.findFirstElement(doc, "words");
        assertEquals("Allegro molto  \u2669 = 120", words.getTextContent());
    }

    private Path writeScore(String measures) throws Exception {
        Path source = tempDir.resolve("score.xml");
        Files.writeString(source, """
                <?xml version="1.0" encoding="UTF-8"?>
                <score-partwise version="4.0">
                  <part-list><score-part id="P1"><part-name>Sax</part-name></score-part></part-list>
                  <part id="P1">
                """ + measures + """
                  </part>
                </score-partwise>
                """);
        return source;
    }

    private Document prepareAndParse(Path source) throws Exception {
        Path prepared = MusicXmlPreprocessor.prepare(source, "Title", 120.0);
        try {
            return MusicXmlLoader.parse(prepared);
        } finally {
            Files.deleteIfExists(prepared);
        }
    }
}
