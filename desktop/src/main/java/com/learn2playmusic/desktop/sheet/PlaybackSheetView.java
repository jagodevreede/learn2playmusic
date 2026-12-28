package com.learn2playmusic.desktop.sheet;

import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import java.util.List;
import javafx.scene.paint.Color;

/** The sheet-view operations a play-through needs (small enough to fake in tests). */
public interface PlaybackSheetView {

    List<NoteAnchor> getSoundingAnchors();

    boolean hasHighlight(MusicElement element);

    void highlight(MusicElement element, Color color);

    void clearHighlight(MusicElement element);

    void clearAllHighlights();

    void setCursorQuarters(double quarters);

    void scrollToQuarters(double quarters);
}
