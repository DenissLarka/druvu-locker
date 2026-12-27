package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import java.io.IOException;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.scene.control.TextField;
import javafx.stage.Window;

/**
 * Asks for a name, for a folder or a file. The work that needs it runs from here, so that a name that is taken or
 * impossible is told beside the field, where it can be put right.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class NameDialog {

    /** What is done with the name. */
    @FunctionalInterface
    interface NamedWork {
        void run(String name) throws IOException;
    }

    private final FormDialog form;
    private final TextField name = new TextField();
    private int selectedLength;

    NameDialog(FxExec exec, Window owner, String title) {
        form = new FormDialog(exec, owner, title, Form.NARROW);
        form.add(Fields.labelled("Name", name));
    }

    /** Fills in the name that there is now, with the first part of it selected: typing replaces that part. */
    NameDialog offering(String now, String firstPart) {
        name.setText(now);
        selectedLength = firstPart.length();
        return this;
    }

    /**
     * Shows the dialog, and returns at once.
     *
     * @param action what the button says
     * @param workingText what it says while the work runs
     * @param title names the work in the status bar, as in "rename notes.md"
     * @param onDone runs on the FX thread when the work is done
     */
    void show(String action, String workingText, String title, NamedWork work, Runnable onDone) {
        final BooleanBinding isTyped =
                Bindings.createBooleanBinding(() -> !name.getText().isBlank(), name.textProperty());
        form.addAction(action, workingText, isTyped, () -> {
            final String typed = name.getText().strip();
            form.run(
                    title,
                    () -> {
                        work.run(typed);
                        return typed;
                    },
                    done -> onDone.run());
        });
        form.show();
        name.requestFocus(); // selects everything
        name.selectRange(0, selectedLength);
    }
}
