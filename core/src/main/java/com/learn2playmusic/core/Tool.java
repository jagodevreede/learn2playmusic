package com.learn2playmusic.core;

import com.learn2playmusic.core.model.Measure;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public final class Tool {

    private Tool() { }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("Usage: java ... com.learn2playmusic.core.Tool <file.mxl|file.xml>");
            System.exit(2);
        }
        Path path = Paths.get(args[0]);
        File file = path.toFile();
        
        MusicXmlParser parser = new MusicXmlParser();
        Score score = parser.parse(file);
        
        System.out.println("OK title=" + score.getTitle());
        System.out.println("OK divisions=" + score.getDivisions());
        System.out.println("OK tempoBpm=" + score.getTempoBpm());
        System.out.println("OK notes=" + score.getNotes().size());
        System.out.println("OK measures=" + score.getMeasures().size());
        
        for (Note note : score.getNotes()) {
            System.out.printf("  %s midi=%d start=%d dur=%d type=%s freq=%.2f%n",
                    note.isRest ? "Rest" : note.step + (note.alter == 1 ? "#" : note.alter == -1 ? "b" : "") + note.octave,
                    note.midiNote, note.startTick, note.durationTicks,
                    note.type, note.getFrequency());
        }
    }
}