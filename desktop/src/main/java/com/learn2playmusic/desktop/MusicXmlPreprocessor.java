package com.learn2playmusic.desktop;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Pre-processing pass before Sheetmusic4J renders a MuseScore-exported score. */
final class MusicXmlPreprocessor {

    private MusicXmlPreprocessor() { }

    /** Returns a temporary, cleaned .xml file ready for ScoreFile.load. */
    static Path prepare(Path source, String title, double tempoBpm) throws Exception {
        byte[] raw = readScoreXml(source);
        String xml = new String(raw, StandardCharsets.UTF_8)
                .replaceAll("(?s)<!DOCTYPE[^>]*>", "");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        org.w3c.dom.Document doc = factory.newDocumentBuilder().parse(
                new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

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

    private static byte[] readScoreXml(Path source) throws Exception {
        if (!source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mxl")) {
            return Files.readAllBytes(source);
        }
        try (ZipFile zip = new ZipFile(source.toFile())) {
            ZipEntry entry = zip.getEntry("score.xml");
            if (entry == null) {
                entry = zip.stream()
                        .filter(e -> e.getName().endsWith(".xml"))
                        .findFirst().orElse(null);
            }
            if (entry == null) throw new IllegalStateException("No XML score inside .mxl");
            try (InputStream in = zip.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    private static void applyTitle(org.w3c.dom.Document doc, String title) {
        if (title == null || title.isBlank()
                || title.toLowerCase(Locale.ROOT).startsWith("untitled")) return;
        org.w3c.dom.Node workTitle = first(doc, "work-title");
        if (workTitle == null) {
            org.w3c.dom.Node work = first(doc, "work");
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
    private static void removeInstrumentNames(org.w3c.dom.Document doc) {
        for (String tag : new String[] { "part-name", "part-abbreviation" }) {
            org.w3c.dom.NodeList nodes = doc.getElementsByTagName(tag);
            for (int i = 0; i < nodes.getLength(); i++) {
                nodes.item(i).setTextContent("");
            }
        }
    }

    /** Drop long prose directions - they are notes, not tempo/expression marks. */
    private static void removeEditorialWords(org.w3c.dom.Document doc) {
        List<org.w3c.dom.Node> directions = new ArrayList<>();
        org.w3c.dom.NodeList found = doc.getElementsByTagName("direction");
        for (int i = 0; i < found.getLength(); i++) directions.add(found.item(i));

        for (org.w3c.dom.Node direction : directions) {
            StringBuilder text = new StringBuilder();
            appendWords(direction, text);
            String content = text.toString().trim();
            if (content.length() > 80 || content.toLowerCase(Locale.ROOT).contains("slurring may")) {
                org.w3c.dom.Node parent = direction.getParentNode();
                if (parent != null) parent.removeChild(direction);
            }
        }
    }

    private static void appendWords(org.w3c.dom.Node node, StringBuilder out) {
        if ("words".equals(node.getNodeName()) && node.getTextContent() != null) {
            out.append(node.getTextContent().trim()).append(' ');
        }
        org.w3c.dom.NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            appendWords(children.item(i), out);
        }
    }

    /** Engrave "quarter note = N" at the start when the file has no metronome mark. */
    private static void addMetronome(org.w3c.dom.Document doc, double tempoBpm) {
        if (!Double.isFinite(tempoBpm) || tempoBpm <= 0
                || doc.getElementsByTagName("metronome").getLength() > 0) return;

        String mark = "  \u2669 = " + (int) Math.round(tempoBpm);

        // MuseScore prints tempo words (e.g. "Allegro molto") at the same y as
        // our mark; merge them so they don't render on top of each other.
        org.w3c.dom.NodeList words = doc.getElementsByTagName("words");
        for (int i = 0; i < words.getLength(); i++) {
            org.w3c.dom.Node word = words.item(i);
            if (word.getTextContent() != null
                    && word.getTextContent().toLowerCase(Locale.ROOT).contains("allegro")) {
                word.setTextContent(word.getTextContent().trim() + mark);
                return;
            }
        }

        org.w3c.dom.Node measure = firstMeasure(doc);
        if (measure == null) return;

        org.w3c.dom.Element direction = doc.createElement("direction");
        direction.setAttribute("placement", "above");
        org.w3c.dom.Element directionType = doc.createElement("direction-type");
        org.w3c.dom.Element metronome = doc.createElement("metronome");
        org.w3c.dom.Element beatUnit = doc.createElement("beat-unit");
        beatUnit.setTextContent("quarter");
        org.w3c.dom.Element perMinute = doc.createElement("per-minute");
        perMinute.setTextContent(Integer.toString((int) Math.round(tempoBpm)));

        metronome.appendChild(beatUnit);
        metronome.appendChild(perMinute);
        directionType.appendChild(metronome);
        direction.appendChild(directionType);

        org.w3c.dom.Node attributes = null;
        org.w3c.dom.NodeList children = measure.getChildNodes();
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

    private static org.w3c.dom.Node firstMeasure(org.w3c.dom.Document doc) {
        org.w3c.dom.NodeList parts = doc.getElementsByTagName("part");
        for (int i = 0; i < parts.getLength(); i++) {
            org.w3c.dom.NodeList measures = parts.item(i).getChildNodes();
            for (int j = 0; j < measures.getLength(); j++) {
                if ("measure".equals(measures.item(j).getNodeName())) return measures.item(j);
            }
        }
        return null;
    }

    private static org.w3c.dom.Node first(org.w3c.dom.Node node, String tagName) {
        if (tagName.equals(node.getNodeName())) return node;
        org.w3c.dom.NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            org.w3c.dom.Node found = first(children.item(i), tagName);
            if (found != null) return found;
        }
        return null;
    }
}
