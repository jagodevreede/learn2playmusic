package com.learn2playmusic.core.parser;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads MusicXML from plain {@code .xml} or zipped {@code .mxl} files into a
 * secure DOM document (external DTDs are never fetched).
 */
public final class MusicXmlLoader {

    private MusicXmlLoader() { }

    public static Document parse(Path source)
            throws IOException, SAXException, ParserConfigurationException {
        String xml = stripDoctype(new String(readBytes(source), StandardCharsets.UTF_8));
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        try (InputStream in = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))) {
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static byte[] readBytes(Path source) throws IOException {
        String name = source.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".mxl")) {
            return Files.readAllBytes(source);
        }
        try (ZipFile zip = new ZipFile(source.toFile())) {
            ZipEntry entry = zip.getEntry("score.xml");
            if (entry == null) {
                entry = zip.stream()
                        .filter(e -> e.getName().endsWith(".xml"))
                        .findFirst().orElse(null);
            }
            if (entry == null) {
                throw new IllegalStateException("No score.xml or .xml file found in .mxl");
            }
            try (InputStream in = zip.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    /** Remove DOCTYPE declarations so the parser never fetches an external DTD. */
    private static String stripDoctype(String xml) {
        return xml.replaceAll("(?s)<!DOCTYPE[^>]*>", "");
    }

    /** Recursively find the first element with the given tag name. */
    public static Node findFirstElement(Node node, String tagName) {
        if (node.getNodeName().equals(tagName)) {
            return node;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node found = findFirstElement(children.item(i), tagName);
            if (found != null) return found;
        }
        return null;
    }

    /** Trimmed text content of a node, or an empty string when absent. */
    public static String textOf(Node node) {
        return node == null || node.getTextContent() == null ? "" : node.getTextContent().trim();
    }
}
