package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.lib.fx.theme.KitStyles;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * How fields are laid out, with the texts around them.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Fields {

    private Fields() {}

    /** Fields, one under the other. */
    static VBox column(Node... fields) {
        return new VBox(Gaps.MEDIUM, fields);
    }

    /** Parts that belong to one field, one under the other. */
    static VBox group(Node... parts) {
        return new VBox(Gaps.SMALL, parts);
    }

    /** A button beside something else, which takes the width that the button leaves. */
    static HBox beside(Region wide, Labeled button) {
        button.setMinWidth(Region.USE_PREF_SIZE); // or its text is cut
        wide.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(wide, Priority.ALWAYS);
        final HBox row = new HBox(Gaps.SMALL, wide, button);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    static VBox labelled(String text, Control field) {
        return labelled(text, field, field);
    }

    /** @param shown the field with what is around it */
    static VBox labelled(String text, Control field, Node shown) {
        final Label label = new Label(text);
        label.setLabelFor(field);
        return new VBox(Gaps.TINY, label, shown);
    }

    /** Text that explains, less loud than the rest. */
    static Label hint(String text) {
        final Label hint = wrapped(text);
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        return hint;
    }

    /** A line for a problem. It takes no room while there is none. */
    static Label problem() {
        final Label line = wrapped("");
        line.getStyleClass().add(KitStyles.ERROR_LABEL);
        line.visibleProperty().bind(line.textProperty().isNotEmpty());
        line.managedProperty().bind(line.visibleProperty());
        return line;
    }

    private static Label wrapped(String text) {
        final Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE); // or the text is cut instead of wrapped
        return label;
    }
}
