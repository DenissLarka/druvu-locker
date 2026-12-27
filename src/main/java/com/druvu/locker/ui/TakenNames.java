package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.locker.vault.IfTaken;
import com.druvu.locker.vault.TakenName;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * The names that a copy finds taken where it goes, and the question what to do about them.
 *
 * @param copied how many files are copied in all; a folder that is copied as a whole counts as one
 * @param names the taken ones
 * @param canReplace whether the new content may take the place of the old one
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
record TakenNames(int copied, List<TakenName> names, boolean canReplace) {

    private static final int MOST_SHOWN = 5;

    TakenNames {
        names = names.stream()
                .sorted(Comparator.comparing(TakenName::path)) // a disk lists its files in no order
                .toList();
    }

    /** Asks when there are any. Otherwise both are kept, which never loses a file. Empty when the user gives up. */
    Optional<IfTaken> decide(String title, Messages messages) {
        if (names.isEmpty()) {
            return Optional.of(IfTaken.KEEP_BOTH);
        }
        final Question<IfTaken> question = new Question<>(title, line(), "Cancel");
        if (copied > 1) { // otherwise the line has the name
            question.with(list());
        }
        question.explained(explanation());
        if (canReplace) {
            question.answer("Replace", IfTaken.REPLACE);
        }
        return messages.ask(question.safestAnswer("Keep both", IfTaken.KEEP_BOTH));
    }

    private String line() {
        if (copied == 1) {
            return names.getFirst().path() + " is there already";
        }
        return names.size() + " of the " + Wording.files(copied) + (names.size() == 1 ? " is" : " are")
                + " there already";
    }

    private Node list() {
        final VBox list = Fields.group();
        names.stream()
                .limit(MOST_SHOWN)
                .map(name -> new Label(name.path(), Icon.FILE.node(Icon.SMALL)))
                .forEach(list.getChildren()::add);
        if (names.size() > MOST_SHOWN) {
            list.getChildren().add(Fields.hint("and " + (names.size() - MOST_SHOWN) + " more"));
        }
        list.setPadding(new Insets(Gaps.SMALL, Gaps.MEDIUM, Gaps.SMALL, Gaps.MEDIUM));
        list.getStyleClass().addAll(Styles.BORDER_DEFAULT, Styles.BORDER_RADIUS);
        return list;
    }

    private String explanation() {
        return "Keep both adds the new one as " + names.getFirst().numbered() + "."
                + (canReplace ? "\nReplace drops the old content for good." : "");
    }
}
