package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.theme.KitStyles;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.BooleanExpression;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ObservableBooleanValue;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Some fields with one thing to do: the button that does it, and a line that says why it failed. It is a whole screen
 * ({@link FormScreen}) or a dialog ({@link FormDialog}).
 *
 * <p>The work runs in the background. While it does, nothing in the form can be changed and nothing starts twice.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
abstract sealed class Form permits FormScreen, FormDialog {

    /** For fields that hold a word or two. The width of the kit's sign-in form. */
    static final double NARROW = 320;
    /** Shows a suggested password of six words whole. */
    static final double WIDE = 424;

    private final FxExec exec;
    private final VBox fields = Fields.column();
    private final Label problem = Fields.problem();
    private final ReadOnlyBooleanWrapper working = new ReadOnlyBooleanWrapper(this, "working", false);

    Form(FxExec exec) {
        this.exec = exec;
        fields.disableProperty().bind(working);
        KitStyles.install(fields); // the line for a problem has its colour from there
    }

    /** Puts something under what is there already. */
    final void add(Node node) {
        fields.getChildren().add(node);
    }

    /**
     * Adds the button that does what the form is for; Enter in a field presses it too. The line for the reason of a
     * failure goes under all that was added so far.
     *
     * @param workingText what the button says while the work runs
     * @param ready whether the fields hold all that is needed
     */
    final void addAction(String text, String workingText, ObservableBooleanValue ready, Runnable action) {
        final Button button = actionButton(text);
        button.setDefaultButton(true);
        button.disableProperty()
                .bind(BooleanExpression.booleanExpression(ready).not().or(working));
        button.textProperty().bind(working.map(isWorking -> isWorking ? workingText : text));
        button.setOnAction(pressed -> {
            pressed.consume(); // a dialog would close on it
            action.run();
        });
        add(problem);
    }

    /**
     * Does the work in the background, then hands over its result on the FX thread, or tells the user why there is
     * none.
     *
     * @param title names the work in the status bar, when there is one: "rename notes.md"
     */
    final <T> void run(String title, Callable<T> work, Consumer<? super T> onDone) {
        final Node focused = fields.getScene().getFocusOwner();
        problem.setText("");
        working.set(true); // takes the focus away
        // Not whenCompleteAsync: the future would keep to itself what onDone throws.
        exec.supply(title, work)
                .whenComplete((result, failed) -> Platform.runLater(() -> {
                    working.set(false);
                    if (failed == null) {
                        done();
                        onDone.accept(result);
                    } else {
                        problem.setText(FailureText.of(failed));
                        if (focused != null) {
                            focused.requestFocus(); // to try again from there
                        }
                    }
                }));
    }

    /** Says what is wrong before anything was tried. The next {@link #run} takes it away. */
    final void tellProblem(String reason) {
        problem.setText(reason);
    }

    final ReadOnlyBooleanProperty workingProperty() {
        return working.getReadOnlyProperty();
    }

    /** All that was added. */
    final VBox fields() {
        return fields;
    }

    /** Makes the button of the action, at its place. */
    abstract Button actionButton(String text);

    /** The work is done, its result not handed over yet. */
    abstract void done();
}
