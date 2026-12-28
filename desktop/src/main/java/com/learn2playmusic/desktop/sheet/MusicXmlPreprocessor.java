package com.learn2playmusic.desktop.sheet;

import com.learn2playmusic.core.parser.MusicXmlLoader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import static com.learn2playmusic.core.parser.MusicXmlLoader.findFirstElement;

/** Pre-processing pass before Sheetmusic4J renders a MuseScore-exported score. */
final class MusicXmlPreprocessor {

    private MusicXmlPreprocessor() { }

    /** Returns a temporary, cleaned .xml file ready for ScoreFile.load. */
    static Path prepare(Path source, String title, double tempoBpm)
            throws IOException, SAXException, ParserConfigurationException, TransformerException {
        Document doc = MusicXmlLoader.parse(source);

        applyTitle(doc, title);
        removeInstrumentNames(doc);
        removeEditorialWords(doc);
        addMetronome(doc, tempoBpm);

        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        transformer.transform(new DOMSource(doc), new StreamResult(bytes));

        Path temp = Files.createTempFile("learn2playmusic-score-", ".xml");
        Files.write(temp, bytes.toByteArray());
        temp.toFile().deleteOnExit();
        return temp;
    }

    private static void applyTitle(Document doc, String title) {
        if (title == null || title.isBlank()
                || title.toLowerCase(Locale.ROOT).startsWith("untitled")) return;
        Node workTitle = findFirstElement(doc, "work-title");
        if (workTitle == null) {
            Node work = findFirstElement(doc, "work");
            if (work == null) return;
            workTitle = doc.createElement("work-title");
            work.appendChild(workTitle);
        }
        workTitle.setTextContent(title);
    }

    /**
     * Clear the part name/abbreviation so the engraver doesn't print an instrument
     * label at the start of every system (which reads as "on every bar"). The
     * source files already set {@code print-object="no"} on these, but
     * Sheetmusic4J ignores that attribute and draws the label anyway.
     */
    private static void removeInstrumentNames(Document doc) {
        for (String tag : new String[] { "part-name", "part-abbreviation" }) {
            NodeList nodes = doc.getElementsByTagName(tag);
            for (int i = 0; i < nodes.getLength(); i++) {
                nodes.item(i).setTextContent("");
            }
        }
    }

    /** Drop long prose directions - they are notes, not tempo/expression marks. */
    private static void removeEditorialWords(Document doc) {
        List<Node> directions = new ArrayList<>();
        NodeList found = doc.getElementsByTagName("direction");
        for (int i = 0; i < found.getLength(); i++) directions.add(found.item(i));

        for (Node direction : directions) {
            StringBuilder text = new StringBuilder();
            appendWords(direction, text);
            String content = text.toString().trim();
            if (content.length() > 80 || content.toLowerCase(Locale.ROOT).contains("slurring may")) {
                Node parent = direction.getParentNode();
                if (parent != null) parent.removeChild(direction);
            }
        }
    }

    private static void appendWords(Node node, StringBuilder out) {
        if ("words".equals(node.getNodeName()) && node.getTextContent() != null) {
            out.append(node.getTextContent().trim()).append(' ');
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            appendWords(children.item(i), out);
        }
    }

    /** Engrave "quarter note = N" at the start when the file has no metronome mark. */
    private static void addMetronome(Document doc, double tempoBpm) {
        if (!Double.isFinite(tempoBpm) || tempoBpm <= 0
                || doc.getElementsByTagName("metronome").getLength() > 0) return;

        String mark = "  \u2669 = " + (int) Math.round(tempoBpm);
        Node measure = firstMeasure(doc);
        if (measure == null) return;

        // MuseScore prints tempo words (e.g. "Allegro molto") at the same y as
        // our mark; merge them into the first measure's words so they don't
        // render on top of each other. Later tempo changes are left alone.
        Node tempoWord = findWordContaining(measure, "allegro");
        if (tempoWord != null) {
            tempoWord.setTextContent(tempoWord.getTextContent().trim() + mark);
            return;
        }

        Element direction = doc.createElement("direction");
        direction.setAttribute("placement", "above");
        Element directionType = doc.createElement("direction-type");
        Element metronome = doc.createElement("metronome");
        Element beatUnit = doc.createElement("beat-unit");
        beatUnit.setTextContent("quarter");
        Element perMinute = doc.createElement("per-minute");
        perMinute.setTextContent(Integer.toString((int) Math.round(tempoBpm)));

        metronome.appendChild(beatUnit);
        metronome.appendChild(perMinute);
        directionType.appendChild(metronome);
        direction.appendChild(directionType);

        Node attributes = null;
        NodeList children = measure.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if ("attributes".equals(children.item(i).getNodeName())) {
                attributes = children.item(i);
                break;
            }
        }
        if (attributes == null) {
            measure.appendChild(direction);
        } else {
            measure.insertBefore(direction, attributes.getNextSibling());
        }
    }

    private static Node findWordContaining(Node node, String needle) {
        if ("words".equals(node.getNodeName()) && node.getTextContent() != null
                && node.getTextContent().toLowerCase(Locale.ROOT).contains(needle)) {
            return node;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node found = findWordContaining(children.item(i), needle);
            if (found != null) return found;
        }
        return null;
    }

    private static Node firstMeasure(Document doc) {
        NodeList parts = doc.getElementsByTagName("part");
        for (int i = 0; i < parts.getLength(); i++) {
            NodeList measures = parts.item(i).getChildNodes();
            for (int j = 0; j < measures.getLength(); j++) {
                if ("measure".equals(measures.item(j).getNodeName())) return measures.item(j);
            }
        }
        return null;
    }
}
