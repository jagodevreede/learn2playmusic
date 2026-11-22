package com.learn2playmusic.desktop;

import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import javafx.scene.paint.Color;

import java.util.List;

/** The sheet-view operations a play-through needs (small enough to fake in tests). */
interface PlaybackSheetView {

    List<NoteAnchor> getSoundingAnchors();

    boolean hasHighlight(MusicElement element);

    void highlight(MusicElement element, Color color);

    void clearHighlight(MusicElement element);

    void clearAllHighlights();

    void setCursorQuarters(double quarters);

    void scrollToQuarters(double quarters);
}
