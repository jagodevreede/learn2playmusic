package com.learn2playmusic.core.exercise;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Serialises an {@link Exercise} to MusicXML 4.0. The output deliberately uses
 * the same subset as the original hand-built exercise files (one treble-clef
 * part in 4/4, monophonic notes, metronome mark) so the existing parser and
 * Sheetmusic4J engraver render it without special cases.
 */
public final class ExerciseMusicXml {

    private static final int BAR_TICKS = 16;
    private static final String SHARP_ORDER = "FCGDAEB";
    private static final String FLAT_ORDER = "BEADGCF";

    private ExerciseMusicXml() { }

    public static String write(Exercise exercise, int semitonesDown) {
        return write(exercise, semitonesDown, "Instrument", true, true);
    }

    /**
     * @param semitonesDown how far the written pitch sounds below concert
     *                      pitch (baritone sax = 21), matching
     *                      {@code TransposingInstrument.semitonesDown()}
     * @param instrumentName name placed in the MusicXML part metadata
     */
    public static String write(Exercise exercise, int semitonesDown, String instrumentName) {
        return write(exercise, semitonesDown, instrumentName, true, true);
    }

    /**
     * Write a score window (e.g. Prima Vista's two visible measures).
     * The first measure of the window still carries attributes/clef; a
     * non-opening window omits the tempo mark and a non-final window omits the
     * final barline, so the bar can slide in as part of a longer piece.
     */
    public static String write(Exercise exercise, int semitonesDown, String instrumentName,
                               boolean includeMetronome, boolean finalBarline) {
        if (semitonesDown < 0 || semitonesDown > 48) {
            throw new IllegalArgumentException("Unexpected transposition: " + semitonesDown);
        }
        String title = escape(exercise.title());
        String partName = escape(instrumentName == null || instrumentName.isBlank()
                ? "Instrument" : instrumentName);
        int octaveChange = -Math.floorDiv(semitonesDown, 12);
        int chromatic = -semitonesDown - 12 * octaveChange;

        List<List<ExerciseNote>> measures = splitMeasures(exercise.notes());
        StringBuilder xml = new StringBuilder(8192);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 4.0 Partwise//EN\" ")
                .append("\"http://www.musicxml.org/dtds/partwise.dtd\">\n");
        xml.append("<score-partwise version=\"4.0\">\n");
        xml.append("  <work>\n    <work-title>").append(title).append("</work-title>\n  </work>\n");
        xml.append("""
                  <identification>
                    <creator type="composer">Learn2Play Music</creator>
                    <encoding>
                      <software>Learn2Play Music exercise generator</software>
                      <supports element="accidental" type="yes"/>
                      <supports element="beam" type="yes"/>
                      <supports element="print" attribute="new-page" type="yes" value="yes"/>
                      <supports element="print" attribute="new-system" type="yes" value="yes"/>
                      <supports element="stem" type="yes"/>
                    </encoding>
                  </identification>
                  <defaults>
                    <scaling>
                      <millimeters>7</millimeters>
                      <tenths>40</tenths>
                    </scaling>
                    <page-layout>
                      <page-height>1696.72</page-height>
                      <page-width>1200.33</page-width>
                      <page-margins type="even">
                        <left-margin>85.7143</left-margin>
                        <right-margin>85.7143</right-margin>
                        <top-margin>85.7143</top-margin>
                        <bottom-margin>85.7143</bottom-margin>
                      </page-margins>
                      <page-margins type="odd">
                        <left-margin>85.7143</left-margin>
                        <right-margin>85.7143</right-margin>
                        <top-margin>85.7143</top-margin>
                        <bottom-margin>85.7143</bottom-margin>
                      </page-margins>
                    </page-layout>
                    <appearance>
                      <line-width type="light barline">1.8</line-width>
                      <line-width type="heavy barline">5.5</line-width>
                      <line-width type="beam">5</line-width>
                      <line-width type="bracket">4.5</line-width>
                      <line-width type="dashes">1</line-width>
                      <line-width type="enclosure">1</line-width>
                      <line-width type="ending">1.1</line-width>
                      <line-width type="extend">1</line-width>
                      <line-width type="leger">1.6</line-width>
                      <line-width type="pedal">1.1</line-width>
                      <line-width type="octave shift">1.1</line-width>
                      <line-width type="slur middle">2.1</line-width>
                      <line-width type="slur tip">0.5</line-width>
                      <line-width type="staff">1.1</line-width>
                      <line-width type="stem">1</line-width>
                      <line-width type="tie middle">2.1</line-width>
                      <line-width type="tie tip">0.5</line-width>
                      <line-width type="tuplet bracket">1</line-width>
                      <line-width type="wedge">1.2</line-width>
                      <note-size type="cue">70</note-size>
                      <note-size type="grace">70</note-size>
                      <note-size type="grace-cue">49</note-size>
                    </appearance>
                    <music-font font-family="Leland"/>
                    <word-font font-family="Edwin" font-size="10"/>
                    <lyric-font font-family="Edwin" font-size="10"/>
                  </defaults>
                """);
        xml.append("  <credit page=\"1\">\n")
                .append("    <credit-type>title</credit-type>\n")
                .append("    <credit-words default-x=\"600.17\" default-y=\"1611.01\" justify=\"center\" ")
                .append("valign=\"top\" font-size=\"22\">").append(title).append("</credit-words>\n")
                .append("  </credit>\n")
                .append("  <credit page=\"1\">\n")
                .append("    <credit-type>composer</credit-type>\n")
                .append("    <credit-words default-x=\"1114.62\" default-y=\"1511.01\" justify=\"right\" ")
                .append("valign=\"bottom\">Learn2Play Music</credit-words>\n")
                .append("  </credit>\n");
        xml.append("  <part-list>\n    <score-part id=\"P1\">\n")
                .append("      <part-name print-object=\"no\">").append(partName).append("</part-name>\n")
                .append("      <part-abbreviation print-object=\"no\"></part-abbreviation>\n")
                .append("      <score-instrument id=\"P1-I1\">\n")
                .append("        <instrument-name>").append(partName).append("</instrument-name>\n")
                .append("      </score-instrument>\n")
                .append("      <midi-device id=\"P1-I1\" port=\"1\"></midi-device>\n")
                .append("      <midi-instrument id=\"P1-I1\">\n")
                .append("        <midi-channel>1</midi-channel>\n")
                .append("        <midi-program>68</midi-program>\n")
                .append("        <volume>78.7402</volume>\n")
                .append("        <pan>0</pan>\n")
                .append("      </midi-instrument>\n")
                .append("    </score-part>\n  </part-list>\n");
        xml.append("  <part id=\"P1\">\n");

        for (int m = 0; m < measures.size(); m++) {
            boolean first = m == 0;
            boolean last = m == measures.size() - 1;
            xml.append("    <measure number=\"").append(m + 1).append("\">\n");
            if (first) {
                xml.append("      <print>\n")
                        .append("        <system-layout>\n")
                        .append("          <system-margins>\n")
                        .append("            <left-margin>50</left-margin>\n")
                        .append("            <right-margin>0</right-margin>\n")
                        .append("          </system-margins>\n")
                        .append("          <top-system-distance>170</top-system-distance>\n")
                        .append("        </system-layout>\n")
                        .append("      </print>\n")
                        .append("      <attributes>\n")
                        .append("        <divisions>4</divisions>\n")
                        .append("        <key>\n")
                        .append("          <fifths>").append(exercise.fifths()).append("</fifths>\n")
                        .append("        </key>\n")
                        .append("        <time>\n")
                        .append("          <beats>4</beats>\n")
                        .append("          <beat-type>4</beat-type>\n")
                        .append("        </time>\n")
                        .append("        <clef>\n")
                        .append("          <sign>G</sign>\n")
                        .append("          <line>2</line>\n")
                        .append("        </clef>\n");
                if (semitonesDown != 0) {
                    xml.append("        <transpose>\n")
                            .append("          <chromatic>").append(chromatic).append("</chromatic>\n")
                            .append("          <octave-change>").append(octaveChange)
                            .append("</octave-change>\n")
                            .append("        </transpose>\n");
                }
                xml.append("      </attributes>\n");
                if (includeMetronome) {
                    xml.append("      <direction placement=\"above\">\n")
                            .append("        <direction-type>\n")
                            .append("          <metronome parentheses=\"no\">\n")
                            .append("            <beat-unit>quarter</beat-unit>\n")
                            .append("            <per-minute>").append(exercise.tempoBpm())
                            .append("</per-minute>\n")
                            .append("          </metronome>\n")
                            .append("        </direction-type>\n")
                            .append("        <sound tempo=\"").append(exercise.tempoBpm()).append("\"/>\n")
                            .append("      </direction>\n");
                }
            }

            Map<String, Integer> measureAlterations = new HashMap<>();
            for (ExerciseNote note : measures.get(m)) {
                appendNote(xml, exercise.fifths(), measureAlterations, note);
            }

            if (last && finalBarline) {
                xml.append("      <barline location=\"right\">\n")
                        .append("        <bar-style>light-heavy</bar-style>\n")
                        .append("      </barline>\n");
            }
            xml.append("    </measure>\n");
        }
        xml.append("  </part>\n</score-partwise>\n");
        return xml.toString();
    }

    private static List<List<ExerciseNote>> splitMeasures(List<ExerciseNote> notes) {
        List<List<ExerciseNote>> measures = new ArrayList<>();
        List<ExerciseNote> current = new ArrayList<>();
        int cursor = 0;
        for (ExerciseNote note : notes) {
            current.add(note);
            cursor += note.ticks();
            if (cursor == BAR_TICKS) {
                measures.add(current);
                current = new ArrayList<>();
                cursor = 0;
            }
        }
        if (!current.isEmpty()) {
            throw new IllegalArgumentException("Exercise does not fill complete bars");
        }
        return measures;
    }

    private static void appendNote(StringBuilder xml, int fifths,
                                   Map<String, Integer> measureAlterations, ExerciseNote note) {
        WrittenPitch pitch = note.pitch();
        String noteKey = pitch.step() + pitch.octave();
        int currentAlter = measureAlterations.getOrDefault(noteKey, keyAlter(fifths, pitch.step()));
        String accidental = null;
        if (pitch.alter() != currentAlter) {
            accidental = accidentalName(pitch.alter());
            measureAlterations.put(noteKey, pitch.alter());
        }

        xml.append("      <note>\n        <pitch>\n");
        xml.append("          <step>").append(pitch.step()).append("</step>\n");
        if (pitch.alter() != 0) {
            xml.append("          <alter>").append(pitch.alter()).append("</alter>\n");
        }
        xml.append("          <octave>").append(pitch.octave()).append("</octave>\n");
        xml.append("        </pitch>\n");
        xml.append("        <duration>").append(note.ticks()).append("</duration>\n");
        xml.append("        <voice>1</voice>\n");
        xml.append("        <type>").append(typeName(note.ticks())).append("</type>\n");
        if (isDotted(note.ticks())) {
            xml.append("        <dot/>\n");
        }
        if (accidental != null) {
            xml.append("        <accidental>").append(accidental).append("</accidental>\n");
        }
        xml.append("      </note>\n");
    }

    private static int keyAlter(int fifths, String step) {
        if (fifths > 0) {
            int index = SHARP_ORDER.indexOf(step);
            return index >= 0 && index < fifths ? 1 : 0;
        }
        if (fifths < 0) {
            int index = FLAT_ORDER.indexOf(step);
            return index >= 0 && index < -fifths ? -1 : 0;
        }
        return 0;
    }

    private static String accidentalName(int alter) {
        return switch (alter) {
            case 1 -> "sharp";
            case -1 -> "flat";
            case 0 -> "natural";
            default -> throw new IllegalArgumentException("Unsupported accidental: " + alter);
        };
    }

    private static String typeName(int ticks) {
        return switch (ticks) {
            case 1 -> "16th";
            case 2, 3 -> "eighth";
            case 4, 6 -> "quarter";
            case 8, 12 -> "half";
            case 16 -> "whole";
            default -> throw new IllegalArgumentException("Unsupported note duration: " + ticks);
        };
    }

    private static boolean isDotted(int ticks) {
        return ticks == 3 || ticks == 6 || ticks == 12;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
