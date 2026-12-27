package com.druvu.locker.ui;

import atlantafx.base.controls.Message;
import atlantafx.base.theme.Styles;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * The fields for choosing a password: it is typed twice, or suggested and typed once. {@link #completeProperty} tells
 * when it is long enough and both are the same.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class NewPassword {

    /** The one rule. Length is what makes a password hard to guess; rules about its characters make it hard to keep. */
    static final int MIN_LENGTH = 16;

    private final PasswordField password = new PasswordField();
    /** The same password, to be read. Shown once one was suggested: it has to be written down. */
    private final TextField readable = new TextField();

    private final PasswordField again = new PasswordField();
    private final ReadOnlyBooleanWrapper complete = new ReadOnlyBooleanWrapper(this, "complete");
    private final VBox fields;

    /**
     * @param name what the password is called: "Password", "New password"
     * @param advice what to know before it is set, told together with the warning that it cannot be recovered
     */
    NewPassword(String name, String advice) {
        readable.textProperty().bindBidirectional(password.textProperty());
        readable.setVisible(false);
        password.visibleProperty().bind(readable.visibleProperty().not());
        complete.bind(Bindings.createBooleanBinding(
                () -> isLongEnough() && password.getText().equals(again.getText()),
                password.textProperty(),
                again.textProperty()));

        final Label difference = Fields.problem();
        difference
                .textProperty()
                .bind(Bindings.createStringBinding(
                        () -> password.getText().startsWith(again.getText()) ? "" : "The two passwords differ",
                        password.textProperty(),
                        again.textProperty()));

        final Message warning = new Message("A forgotten password cannot be recovered", advice);
        warning.getStyleClass().add(Styles.WARNING);

        fields = Fields.column(
                Fields.group(Fields.labelled(name, password, new StackPane(password, readable)), suggestion()),
                Fields.labelled(name + " again", again),
                difference,
                warning);
    }

    Node node() {
        return fields;
    }

    /** Whether there is a password to use: long enough, and typed the same way twice. */
    ReadOnlyBooleanProperty completeProperty() {
        return complete.getReadOnlyProperty();
    }

    char[] password() {
        return password.getText().toCharArray();
    }

    private Node suggestion() {
        final Button suggest = new Button("Suggest a password");
        suggest.setOnAction(pressed -> suggest());
        return Fields.beside(Fields.hint("At least " + MIN_LENGTH + " characters,\nspaces are welcome"), suggest);
    }

    private void suggest() {
        readable.setText(PasswordWords.suggest());
        readable.setVisible(true);
        again.clear();
        again.requestFocus(); // typing it once shows that it was written down
    }

    private boolean isLongEnough() {
        final String text = password.getText();
        return text.codePointCount(0, text.length()) >= MIN_LENGTH;
    }
}
