package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.TraversalDirection;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * A form over the window. It closes when its work is done, or when the user gives up. While the work runs it stays.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class FormDialog extends Form {

    private final Dialog<Void> dialog = new Dialog<>();

    FormDialog(FxExec exec, Window owner, String title, double width) {
        super(exec);
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.getDialogPane().setContent(fields());
        dialog.getDialogPane().setPrefWidth(width);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.CANCEL).disableProperty().bind(workingProperty());
        dialog.setOnCloseRequest(this::stayWhileWorking); // the Escape key
        // Its close button. The window would close even when the dialog refuses to.
        window().addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, this::stayWhileWorking);
        // A reason for a failure or a wrapped text makes the form higher than the window was made for. The window can
        // measure it only after the layout that changes the height.
        fields().heightProperty().addListener(changed -> Platform.runLater(this::growWithTheFields));
    }

    /** Shows it with the cursor in the first field, and returns at once. */
    void show() {
        dialog.show(); // puts the focus on its default button
        fields().requestFocusTraversal(TraversalDirection.NEXT);
    }

    @Override
    Button actionButton(String text) {
        final ButtonType type = new ButtonType(text, ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().add(type);
        final Button button = (Button) dialog.getDialogPane().lookupButton(type);
        // The dialog closes on every press of its buttons that nobody consumed, and it is asked before the button is.
        button.addEventFilter(ActionEvent.ACTION, pressed -> {
            pressed.consume();
            button.getOnAction().handle(pressed);
        });
        return button;
    }

    @Override
    void done() {
        dialog.close();
    }

    private void stayWhileWorking(Event closing) {
        if (workingProperty().get()) {
            closing.consume();
        }
    }

    private void growWithTheFields() {
        if (dialog.isShowing()) {
            window().sizeToScene();
        }
    }

    private Window window() {
        return dialog.getDialogPane().getScene().getWindow();
    }
}
