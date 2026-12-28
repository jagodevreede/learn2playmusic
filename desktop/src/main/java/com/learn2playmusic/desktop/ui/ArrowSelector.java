package com.learn2playmusic.desktop.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Chevron-style option stepper: {@code ‹  CAPTION 2 / 8  /  Value  ›}.
 *
 * <p>Used for the main-menu instrument picker and the difficulty pickers. Click
 * either arrow (or press Left/Right while focused) to cycle through the values
 * with wrap-around. Programmatic {@link #setValue} calls do not fire the change
 * callback, so settings screens can refresh without feeding values back.
 */
public final class ArrowSelector<T> extends HBox {

    private final List<T> values;
    private final Function<T, String> labeler;
    private final String caption;
    private final Label captionLabel = new Label();
    private final Label valueLabel = new Label();
    private final Button previousButton;
    private final Button nextButton;
    private Consumer<T> onChanged = value -> { };
    private boolean wrap = true;
    private int index = 0;

    public ArrowSelector(String caption, List<T> values, Function<T, String> labeler,
                         double valueMinWidth) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("ArrowSelector needs at least one value");
        }
        this.values = new ArrayList<>(values);
        this.labeler = labeler;
        this.caption = caption == null ? "" : caption;

        getStyleClass().add("arrow-selector");
        setSpacing(8);
        setAlignment(Pos.CENTER_LEFT);
        setMaxWidth(Region.USE_PREF_SIZE);
        setMaxHeight(Region.USE_PREF_SIZE);
        setFocusTraversable(true);

        captionLabel.getStyleClass().add("arrow-selector-caption");
        valueLabel.getStyleClass().add("arrow-selector-value");
        VBox text = new VBox(1, captionLabel, valueLabel);
        text.setAlignment(Pos.CENTER_LEFT);
        text.setMinWidth(valueMinWidth);
        text.setPrefWidth(valueMinWidth);

        String noun = this.caption.isBlank()
                ? "option" : this.caption.toLowerCase(Locale.ROOT);
        previousButton = arrowButton("\u2039", "Previous " + noun + " (Left arrow)", -1);
        nextButton = arrowButton("\u203A", "Next " + noun + " (Right arrow)", 1);

        getChildren().addAll(previousButton, text, nextButton);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
        updateLabels();
    }

    private Button arrowButton(String glyph, String tooltip, int delta) {
        Button button = new Button(glyph);
        button.getStyleClass().add("arrow-selector-arrow");
        button.setFocusTraversable(false);
        button.setTooltip(new Tooltip(tooltip));
        button.setOnAction(e -> {
            step(delta);
            requestFocus();
        });
        return button;
    }

    /** Programmatically show a value without firing the change callback. */
    public void setValue(T value) {
        int newIndex = values.indexOf(value);
        if (newIndex < 0) {
            throw new IllegalArgumentException("Unknown value: " + value);
        }
        index = newIndex;
        updateLabels();
    }

    /**
     * Replace the selectable values without firing the change callback. Keeps
     * the current selection when it is still present; otherwise shows the first
     * value. Used by the settings menu for an arbitrary manual BPM.
     */
    public void setValues(List<T> newValues) {
        if (newValues == null || newValues.isEmpty()) {
            throw new IllegalArgumentException("ArrowSelector needs at least one value");
        }
        T current = getValue();
        values.clear();
        values.addAll(newValues);
        int currentIndex = values.indexOf(current);
        index = currentIndex >= 0 ? currentIndex : 0;
        updateLabels();
    }

    public T getValue() {
        return values.get(index);
    }

    public void setOnChanged(Consumer<T> onChanged) {
        this.onChanged = onChanged != null ? onChanged : value -> { };
    }

    /** When false, stepping past either end stops at the end instead of wrapping. */
    public void setWrap(boolean wrap) {
        this.wrap = wrap;
    }

    /**
     * Show or hide the left/right chevrons (e.g. hide one at a range limit).
     * Hidden arrows keep their layout space so the selector does not shift.
     */
    public void setArrowVisibility(boolean previousVisible, boolean nextVisible) {
        previousButton.setVisible(previousVisible);
        nextButton.setVisible(nextVisible);
    }

    /** Step to the next value (wrapping around) as a user-initiated change. */
    public void next() {
        step(1);
    }

    /** Step to the previous value (wrapping around) as a user-initiated change. */
    public void previous() {
        step(-1);
    }

    private void step(int delta) {
        if (isDisabled() || values.size() <= 1) return;
        int target;
        if (wrap) {
            target = nextIndex(index, values.size(), delta);
        } else {
            target = index + delta;
            if (target < 0 || target >= values.size()) return;
        }
        index = target;
        updateLabels();
        onChanged.accept(getValue());
    }

    static int nextIndex(int current, int size, int delta) {
        return Math.floorMod(current + delta, size);
    }

    private void updateLabels() {
        String position = (index + 1) + " / " + values.size();
        captionLabel.setText(caption.isBlank() ? position : caption + "   " + position);
        valueLabel.setText(labeler.apply(getValue()));
    }

    private void handleKeyPressed(KeyEvent event) {
        if (event.isConsumed() || isDisabled()
                || event.isMetaDown() || event.isControlDown() || event.isAltDown()) {
            return;
        }
        if (event.getCode() == KeyCode.LEFT) {
            previous();
            event.consume();
        } else if (event.getCode() == KeyCode.RIGHT) {
            next();
            event.consume();
        }
    }
}
