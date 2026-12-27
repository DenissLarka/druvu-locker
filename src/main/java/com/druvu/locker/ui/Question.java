package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * A question over the window: one line, what explains it, and the buttons to answer with. One of them is the way out,
 * which is no answer; closing the dialog is the same.
 *
 * @param <A> what an answer is
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class Question<A> {

    private static final double WIDTH = 440;

    private final Dialog<A> dialog = new Dialog<>();
    private final VBox content = Fields.column();
    private final Map<ButtonType, A> answers = new HashMap<>();
    /** What Enter presses: it must do no harm to a user who did not read. */
    private Button safest;

    Question(String title, String line, String wayOut) {
        final Label asked = new Label(line);
        asked.getStyleClass().add(Styles.TEXT_BOLD);
        asked.setWrapText(true);
        content.getChildren().add(asked);

        dialog.setTitle(title);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(WIDTH);
        dialog.setResultConverter(answers::get);
        safest = button(new ButtonType(wayOut, ButtonData.CANCEL_CLOSE));
    }

    /** Puts something under what is there already. */
    Question<A> with(Node node) {
        content.getChildren().add(node);
        return this;
    }

    Question<A> explained(String text) {
        return with(Fields.hint(text));
    }

    Question<A> answer(String text, A answer) {
        answerButton(text, ButtonData.YES, answer);
        return this;
    }

    /** An answer that takes something away for good. */
    Question<A> dangerousAnswer(String text, A answer) {
        answerButton(text, ButtonData.YES, answer).getStyleClass().addAll(Styles.DANGER, Styles.BUTTON_OUTLINED);
        return this;
    }

    /** An answer that does even less harm than the way out: Enter gives it. */
    Question<A> safestAnswer(String text, A answer) {
        safest = answerButton(text, ButtonData.OK_DONE, answer);
        return this;
    }

    /** Shows it, and waits for an answer. */
    Optional<A> ask(Window owner) {
        prepare(owner);
        return dialog.showAndWait();
    }

    /** Shows it, and returns at once: for something to read, where nothing depends on the answer. */
    void tell(Window owner) {
        prepare(owner);
        dialog.show();
    }

    private void prepare(Window owner) {
        // The dialog makes a default button of the first "yes" it finds.
        answers.keySet().forEach(type -> buttonOf(type).setDefaultButton(false));
        safest.setDefaultButton(true);
        dialog.setOnShown(shown -> safest.requestFocus()); // or the space bar presses another one
        dialog.initOwner(owner);
    }

    /** Closes it without an answer: what it asks no longer matters. */
    void takeBack() {
        dialog.close();
    }

    private Button answerButton(String text, ButtonData place, A answer) {
        final ButtonType type = new ButtonType(text, place);
        answers.put(type, answer);
        return button(type);
    }

    private Button button(ButtonType type) {
        dialog.getDialogPane().getButtonTypes().add(type);
        return buttonOf(type);
    }

    private Button buttonOf(ButtonType type) {
        return (Button) dialog.getDialogPane().lookupButton(type);
    }
}
