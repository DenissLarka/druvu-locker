package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.lib.fx.exec.FxExec;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * A form that is all there is in the window: a title, the fields, the button under them.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class FormScreen extends Form {

    private final ScrollPane node;

    FormScreen(FxExec exec, String title, double width) {
        super(exec);
        final Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add(Styles.TITLE_3);
        add(titleLabel);
        fields().setPadding(new Insets(Gaps.EDGE));
        fields().setMaxWidth(width);
        fields().setMaxHeight(Region.USE_PREF_SIZE);

        // Centred while the window has the room, scrolled when it has not.
        node = new ScrollPane(new StackPane(fields()));
        node.setFitToWidth(true);
        node.setFitToHeight(true);
    }

    Node node() {
        return node;
    }

    /** Adds a quiet button for doing something else instead. */
    void addWayOut(String text, Runnable action) {
        final Button button = new Button(text);
        button.getStyleClass().addAll(Styles.FLAT, Styles.ACCENT);
        button.setOnAction(pressed -> action.run());
        final HBox centred = new HBox(button);
        centred.setAlignment(Pos.CENTER);
        add(centred);
    }

    @Override
    Button actionButton(String text) {
        final Button button = new Button(text);
        button.setMaxWidth(Double.MAX_VALUE);
        add(button);
        return button;
    }

    @Override
    void done() {
        // The next screen takes its place.
    }
}
