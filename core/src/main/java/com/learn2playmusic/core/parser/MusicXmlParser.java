package com.learn2playmusic.core.parser;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.music.PitchMath;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static com.learn2playmusic.core.parser.MusicXmlLoader.findFirstElement;
import static com.learn2playmusic.core.parser.MusicXmlLoader.textOf;

/**
 * Simple MusicXML parser for the learning-game use case.
 * <p>
 * Parses plain {@code .xml} and zipped {@code .mxl} files (the {@code score.xml}
 * entry, or the first {@code .xml} entry). It expects monophonic, single-voice
 * music for the sax and builds a flat list of {@link Note}s with absolute tick
 * positions.
 */
public final class MusicXmlParser {

    private MusicXmlParser() { }

    /** Parses a MusicXML file (plain .xml or .mxl zip) into a {@link Score}. */
    public static Score parse(File inputFile)
            throws IOException, SAXException, ParserConfigurationException {
        Document doc = MusicXmlLoader.parse(inputFile.toPath());

        int divisions = parseInt(textOf(findFirstElement(doc, "divisions")), 4);

        // TODO: "Auto-Detected" in the UI currently means "read from the score".
        //       Detect the tempo from the first two bars of live audio instead.
        double tempoBpm = extractTempo(doc, 60.0);

        // MuseScore/Flat.io files often use a placeholder <work-title> and put the
        // real title in <movement-title> or the first <credit-words> element.
        String title = textOf(findFirstElement(doc, "work-title"));
        if (isPlaceholderTitle(title)) {
            title = textOf(findFirstElement(doc, "movement-title"));
        }
        if (isPlaceholderTitle(title)) {
            title = textOf(findFirstElement(doc, "credit-words"));
        }
        if (isPlaceholderTitle(title)) {
            title = "Untitled";
        }

        // Extract notes from all <part><measure> sections
        List<Note> allNotes = new ArrayList<>();
        List<Measure> allMeasures = new ArrayList<>();
        double transposeSemitones = computeTranspose(doc);
        NodeList partList = doc.getElementsByTagName("part");
        for (int p = 0; p < partList.getLength(); p++) {
            Node part = partList.item(p);
            // We'll only use the first part (P1) for now.
            Node idAttr = part.getAttributes().getNamedItem("id");
            if (idAttr == null || !idAttr.getNodeValue().equals("P1")) {
                continue;
            }

            NodeList measureList = part.getChildNodes();
            int globalTick = 0;
            for (int m = 0; m < measureList.getLength(); m++) {
                Node measure = measureList.item(m);
                if (!measure.getNodeName().equals("measure")) continue;

                int measureNumber = 1;
                Node numberAttr = measure.getAttributes().getNamedItem("number");
                if (numberAttr != null) {
                    measureNumber = parseInt(numberAttr.getNodeValue(), 1);
                }

                List<Note> measureNotes = new ArrayList<>();
                NodeList noteNodes = measure.getChildNodes();
                for (int n = 0; n < noteNodes.getLength(); n++) {
                    Node noteNode = noteNodes.item(n);
                    if (!noteNode.getNodeName().equals("note")) continue;
                    Note note = parseNote(noteNode, globalTick, divisions, transposeSemitones);
                    if (note != null) {
                        measureNotes.add(note);
                        allNotes.add(note);
                        globalTick += note.durationTicks;
                    }
                }
                allMeasures.add(new Measure(measureNumber, measureNotes));
            }
        }

        allNotes.sort(Comparator.comparingInt(note -> note.startTick));
        return new Score(divisions, allMeasures, allNotes, tempoBpm, title, transposeSemitones);
    }

    /** Compute transposition semitone offset from <transpose> elements (e.g., baritone sax = -21). */
    private static double computeTranspose(Document doc) {
        NodeList transposeNodes = doc.getElementsByTagName("transpose");
        for (int i = 0; i < transposeNodes.getLength(); i++) {
            Node transpose = transposeNodes.item(i);
            int chromatic = parseInt(textOf(findFirstElement(transpose, "chromatic")), 0);
            int octaveChange = parseInt(textOf(findFirstElement(transpose, "octave-change")), 0);
            return chromatic + octaveChange * 12.0;
        }
        return 0.0;
    }

    /**
     * Read the score's starting tempo. The first {@code <sound>} element often only
     * carries dynamics (e.g. {@code <sound dynamics="124.44"/>}), so scan all of them
     * for a usable {@code tempo} attribute before falling back to
     * {@code <metronome><per-minute>}.
     */
    private static double extractTempo(Document doc, double fallback) {
        NodeList sounds = doc.getElementsByTagName("sound");
        for (int i = 0; i < sounds.getLength(); i++) {
            Node attr = sounds.item(i).getAttributes().getNamedItem("tempo");
            if (attr == null) continue;
            double bpm = parsePositiveDouble(attr.getNodeValue());
            if (bpm > 0) return bpm;
        }

        Node metronome = findFirstElement(doc, "metronome");
        if (metronome != null) {
            double bpm = parsePositiveDouble(textOf(findFirstElement(metronome, "per-minute")));
            if (bpm > 0) return bpm;
        }
        return fallback;
    }

    private static double parsePositiveDouble(String text) {
        if (text == null) return -1;
        try {
            double value = Double.parseDouble(text.trim());
            return Double.isFinite(value) && value > 0 ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean isPlaceholderTitle(String title) {
        return title.isEmpty() || title.toLowerCase(Locale.ROOT).startsWith("untitled");
    }

    private static Note parseNote(Node noteNode, int startTick, int divisions,
                                  double transposeSemitones) {
        boolean isRest = findFirstElement(noteNode, "rest") != null;

        String step = "";
        int alter = 0;
        int octave = -1;
        double frequency = 0.0;
        int midiNote = -1;
        if (!isRest) {
            Node pitch = findFirstElement(noteNode, "pitch");
            if (pitch != null) {
                step = textOf(findFirstElement(pitch, "step"));
                alter = parseInt(textOf(findFirstElement(pitch, "alter")), 0);
                octave = parseInt(textOf(findFirstElement(pitch, "octave")), -1);
                if (!step.isEmpty() && octave >= 0) {
                    int writtenMidi = 60 + stepSemitone(step) + alter + (octave - 4) * 12;
                    midiNote = writtenMidi + (int) Math.round(transposeSemitones);
                    frequency = PitchMath.midiToFrequency(writtenMidi + transposeSemitones);
                }
            }
        }

        int duration = parseInt(textOf(findFirstElement(noteNode, "duration")), 0);
        // Grace notes and other zero-duration notes fall back to an eighth note.
        if (duration == 0) {
            duration = divisions / 4;
        }
        int endTick = startTick + duration;

        String type = textOf(findFirstElement(noteNode, "type"));
        int voice = parseInt(textOf(findFirstElement(noteNode, "voice")), 1);

        return new Note(midiNote, frequency, startTick, endTick,
                isRest, voice, type, step, alter, octave);
    }

    private static int stepSemitone(String step) {
        return switch (step) {
            case "C" -> 0;
            case "D" -> 2;
            case "E" -> 4;
            case "F" -> 5;
            case "G" -> 7;
            case "A" -> 9;
            case "B" -> 11;
            default -> 0;
        };
    }

    private static int parseInt(String text, int fallback) {
        if (text == null || text.isEmpty()) return fallback;
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
