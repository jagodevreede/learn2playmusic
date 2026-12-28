package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.desktop.Main;
import java.util.Locale;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

/**
 * Shared top-left navigation button for the full-screen secondary views
 * (exercise library, Prima Vista, Settings). It mirrors the play screen's
 * header button: a left chevron plus the destination name.
 */
final class ScreenBackButton extends Button {

    private String target;

    ScreenBackButton(String target, Runnable onBack) {
        getStyleClass().add("glass-button");
        setOnAction(e -> {
            if (onBack != null) onBack.run();
        });
        StackPane.setAlignment(this, Pos.TOP_LEFT);
        StackPane.setMargin(this, new Insets(16, 0, 0, 58));
        setTarget(target);
    }

    /** Update the label after the chevron ("Main menu", "Practice", ...). */
    void setTarget(String target) {
        String clean = target == null || target.isBlank() ? "Back" : target;
        this.target = clean;
        setText("\u2039  " + clean);
        setTooltip(new Tooltip("Back to " + clean.toLowerCase(Locale.ROOT) + " (Esc)"));
    }

    String getTarget() {
        return target;
    }
}
