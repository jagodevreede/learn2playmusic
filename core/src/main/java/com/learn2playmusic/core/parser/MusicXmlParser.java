package com.learn2playmusic.core.parser;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;
import java.util.ArrayList;
import java.util.List;

/**
 * Simple MusicXML parser for the learning-game use‑case.
 * <p>
 * For now it parses only the ".mxl" ZIP files that contain a `score.xml` at the root.
 * It expects monophonic, single‑voice music for the sax and builds a flat
 * {@link List<Note>} with absolute tick positions.
 * <p>
 * In a later iteration this would be replaced by the official
 * {@code sheetmusic4j} library (which currently is not on Maven Central).
 */
public final class MusicXmlParser {

    /** Parses a MusicXML file (plain .xml or .mxl zip) into a {@link Score}. */
    public static Score parse(File inputFile) throws Exception {
        // Read the raw XML bytes (either from the .mxl ZIP or directly)
        byte[] rawBytes;
        if (inputFile.getName().endsWith(".mxl")) {
            try (ZipFile zip = new ZipFile(inputFile)) {
                ZipEntry entry = zip.getEntry("score.xml");
                if (entry == null) {
                    // try any .xml file
                    ZipEntry candidate = null;
                    for (java.util.Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                        ZipEntry item = e.nextElement();
                        if (item.getName().endsWith(".xml")) {
                            candidate = item;
                            break;
                        }
                    }
                    if (candidate == null) {
                        throw new IllegalStateException("No score.xml or .xml file found in .mxl");
                    }
                    entry = candidate;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    rawBytes = in.readAllBytes();
                }
            }
        } else {
            rawBytes = Files.readAllBytes(inputFile.toPath());
        }

        // MusicXML declares an external DTD (musicxml.org). Strip the DOCTYPE so
        // the parser never tries to fetch it over the network.
        String xml = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
        xml = stripDoctype(xml);
        InputStream inputStream = new ByteArrayInputStream(
                xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        // Use JAXP to parse the XML
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        org.w3c.dom.Document doc = builder.parse(inputStream);
        inputStream.close();

        // Extract global attributes
        int divisions = 4; // default in MusicXML
        double tempoBpm = 60.0;
        String title = "Untitled";

        // TODO: "Auto-Detected" in the UI currently means "read from the score".
        //       Detect the tempo from the first two bars of live audio instead.

        // Find <defaults><divisions>, <sound tempo="..."/> or <direction><metronome>...
        org.w3c.dom.Node divisionsNode = findFirstElement(doc, "divisions");
        if (divisionsNode != null && divisionsNode.getTextContent() != null) {
            divisions = Integer.parseInt(divisionsNode.getTextContent().trim());
        }

        tempoBpm = extractTempo(doc, tempoBpm);

        // MuseScore/Flat.io files often use a placeholder <work-title> and put the
        // real title in <movement-title> or the first <credit-words> element.
        title = textOf(findFirstElement(doc, "work-title"));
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
        List<com.learn2playmusic.core.model.Measure> allMeasures = new ArrayList<>();
        double transposeSemitones = computeTranspose(doc);
        org.w3c.dom.NodeList partList = doc.getElementsByTagName("part");
        for (int p = 0; p < partList.getLength(); p++) {
            org.w3c.dom.Node part = partList.item(p);
            // We'll only use the first part (P1) for now.
            // For a more complete parser you could expose multi‑voice handling.
            org.w3c.dom.Node instrument = part.getAttributes().getNamedItem("id");
            if (instrument == null || !instrument.getNodeValue().equals("P1")) {
                continue;
            }

            org.w3c.dom.NodeList measureList = part.getChildNodes();
            int globalTick = 0;
            List<com.learn2playmusic.core.model.Measure> partMeasures = new ArrayList<>();
            for (int m = 0; m < measureList.getLength(); m++) {
                org.w3c.dom.Node measure = measureList.item(m);
                if (!measure.getNodeName().equals("measure")) continue;

                int measureNumber = 1;
                org.w3c.dom.Node numberAttr = measure.getAttributes().getNamedItem("number");
                if (numberAttr != null) {
                    try {
                        measureNumber = Integer.parseInt(numberAttr.getNodeValue());
                    } catch (NumberFormatException ignored) {}
                }

                List<Note> measureNotes = new ArrayList<>();
                org.w3c.dom.NodeList noteNodes = measure.getChildNodes();
                for (int n = 0; n < noteNodes.getLength(); n++) {
                    org.w3c.dom.Node noteNode = noteNodes.item(n);
                    if (!noteNode.getNodeName().equals("note")) continue;
                    Note note = parseNote(noteNode, globalTick, divisions, transposeSemitones);
                    if (note != null) {
                        measureNotes.add(note);
                        allNotes.add(note);
                        globalTick += note.durationTicks;
                    }
                }
                partMeasures.add(new com.learn2playmusic.core.model.Measure(measureNumber, measureNotes));
            }
            allMeasures.addAll(partMeasures);
        }

        // Sort by startTick (in case parsing order varied)
        allNotes.sort((a, b) -> Integer.compare(a.startTick, b.startTick));

        // Use the measures built directly from the MusicXML <measure> elements
        // (each Measure already contains its own notes with absolute ticks).
        return new Score(divisions, allMeasures, allNotes, tempoBpm, title, transposeSemitones);
    }

    /** Compute transposition semitone offset from <transpose> elements (e.g., baritone sax = -21). */
    private static double computeTranspose(org.w3c.dom.Document doc) {
        org.w3c.dom.NodeList transposeNodes = doc.getElementsByTagName("transpose");
        for (int i = 0; i < transposeNodes.getLength(); i++) {
            org.w3c.dom.Node t = transposeNodes.item(i);
            try {
                int chromatic = 0, octaveChange = 0;
                org.w3c.dom.Node chromNode = findFirstElement(t, "chromatic");
                org.w3c.dom.Node octNode = findFirstElement(t, "octave-change");
                if (chromNode != null && chromNode.getTextContent() != null) {
                    chromatic = Integer.parseInt(chromNode.getTextContent().trim());
                }
                if (octNode != null && octNode.getTextContent() != null) {
                    octaveChange = Integer.parseInt(octNode.getTextContent().trim());
                }
                return (double) (chromatic + octaveChange * 12);
            } catch (Exception ignored) { }
        }
        return 0.0;
    }

    /** Recursively search for the first element with the given tag name. */
    private static org.w3c.dom.Node findFirstElement(org.w3c.dom.Node node, String tagName) {
        if (node.getNodeName().equals(tagName)) {
            return node;
        }
        org.w3c.dom.NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            org.w3c.dom.Node child = children.item(i);
            org.w3c.dom.Node found = findFirstElement(child, tagName);
            if (found != null) return found;
        }
        return null;
    }

    /**
     * Read the score's starting tempo. The first {@code <sound>} element often only
     * carries dynamics (e.g. {@code <sound dynamics="124.44"/>}), so scan all of them
     * for a usable {@code tempo} attribute before falling back to
     * {@code <metronome><per-minute>}.
     */
    private static double extractTempo(org.w3c.dom.Document doc, double fallback) {
        org.w3c.dom.NodeList sounds = doc.getElementsByTagName("sound");
        for (int i = 0; i < sounds.getLength(); i++) {
            org.w3c.dom.Node attr = sounds.item(i).getAttributes().getNamedItem("tempo");
            if (attr == null) continue;
            double bpm = parsePositiveDouble(attr.getNodeValue());
            if (bpm > 0) return bpm;
        }

        org.w3c.dom.Node metronome = findFirstElement(doc, "metronome");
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

    private static String textOf(org.w3c.dom.Node node) {
        return node == null || node.getTextContent() == null ? "" : node.getTextContent().trim();
    }

    private static boolean isPlaceholderTitle(String title) {
        return title.isEmpty() || title.toLowerCase(java.util.Locale.ROOT).startsWith("untitled");
    }

    private static Note parseNote(org.w3c.dom.Node noteNode, int startTick, int divisions, double transposeSemitones) {
        // Determine if it is a rest
        org.w3c.dom.Node restEl = findFirstElement(noteNode, "rest");
        boolean isRest = restEl != null;

        // Extract pitch information (if not a rest)
        String step = ""; int alter = 0; int octave = -1; double frequency = 0.0; int midiNote = -1;
        if (!isRest) {
            org.w3c.dom.Node pitch = findFirstElement(noteNode, "pitch");
            if (pitch != null) {
                org.w3c.dom.Node stepNode = findFirstElement(pitch, "step");
                if (stepNode != null && stepNode.getTextContent() != null) step = stepNode.getTextContent().trim();
                org.w3c.dom.Node alterNode = findFirstElement(pitch, "alter");
                if (alterNode != null && alterNode.getTextContent() != null) {
                    try {
                        alter = Integer.parseInt(alterNode.getTextContent().trim());
                    } catch (NumberFormatException ignored) {}
                }
                org.w3c.dom.Node octaveNode = findFirstElement(pitch, "octave");
                if (octaveNode != null && octaveNode.getTextContent() != null) {
                    try {
                        octave = Integer.parseInt(octaveNode.getTextContent().trim());
                    } catch (NumberFormatException ignored) {}
                }
                // Compute MIDI note based on step, alter, octave
                // MIDI: C4 = 60, A4 = 69 (440 Hz)
                int baseSemitone = switch (step) {
                    case "C" -> 0;
                    case "D" -> 2;
                    case "E" -> 4;
                    case "F" -> 5;
                    case "G" -> 7;
                    case "A" -> 9;
                    case "B" -> 11;
                    default -> 0;
                };
                midiNote = 60 + baseSemitone + alter + (octave - 4) * 12 + (int) Math.round(transposeSemitones);
                frequency = calculateFrequency(step, alter, octave);
                frequency *= Math.pow(2, transposeSemitones / 12.0);
            }
        }

        // Extract duration (in divisions)
        int duration = 0;
        org.w3c.dom.Node durationNode = findFirstElement(noteNode, "duration");
        if (durationNode != null && durationNode.getTextContent() != null) {
            try {
                duration = Integer.parseInt(durationNode.getTextContent().trim());
            } catch (NumberFormatException ignored) {}
        }

        // If duration is 0 (e.g., grace notes) fallback to other clues (type, beam)
        if (duration == 0) {
            // Could use type conversion but we simplify for learning game
            duration = divisions / 4; // default eighth note
        }
        int endTick = startTick + duration;

        // Extract note type (e.g., "quarter", "eighth")
        String type = "";
        org.w3c.dom.Node typeNode = findFirstElement(noteNode, "type");
        if (typeNode != null && typeNode.getTextContent() != null) {
            type = typeNode.getTextContent().trim();
        }

        // Voice number (for potential future multi‑voice support)
        int voice = 1;
        org.w3c.dom.Node voiceNode = noteNode.getAttributes().getNamedItem("voice");
        if (voiceNode != null && !voiceNode.getNodeValue().isEmpty()) {
            try {
                voice = Integer.parseInt(voiceNode.getNodeValue());
            } catch (NumberFormatException ignored) {}
        }

        return new Note(midiNote, frequency, startTick, endTick,
                isRest, voice, type, step, alter, octave);
    }

    /** Convert step, alter, octave to absolute frequency (Hz) assuming 440Hz = A4. */
    private static double calculateFrequency(String step, int alter, int octave) {
        if (step.isEmpty() || octave < 0) return 0.0;
        // Map step letters to semitone offsets from C (C=0)
        int baseSemitone = switch (step) {
            case "C" -> 0;
            case "D" -> 2;
            case "E" -> 4;
            case "F" -> 5;
            case "G" -> 7;
            case "A" -> 9;
            case "B" -> 11;
            default -> 0;
        };
        int semitone = baseSemitone + alter + (octave - 4) * 12;
        // semitone is measured from C4 (MIDI 60); A4 (MIDI 69) is the 440 Hz reference.
        return 440.0 * Math.pow(2, (semitone - 9) / 12.0);
    }

    /** Remove any DOCTYPE declaration from an XML string so the parser won't fetch external DTDs. */
    private static String stripDoctype(String xml) {
        // DOCTYPE may span lines and contain internal subset; non-greedy match up to '>'
        return xml.replaceAll("(?s)<!DOCTYPE[^>]*>", "");
    }
}