package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.lib.fx.status.StatusBarModel;
import com.druvu.locker.vault.FolderSize;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The strip under the open vault: on the left what runs and how far it is, on the right how much is in the vault.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultStatusBar {

    private static final double PROGRESS_WIDTH = 160;

    private final VBox node;

    VaultStatusBar(StatusBarModel status, VaultWork work, ObservableValue<FolderSize> total) {
        final Label message = new Label();
        message.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> message(
                                status.messageProperty().get(),
                                work.cancelledProperty().get()),
                        status.messageProperty(),
                        work.cancelledProperty()));

        // Hidden and not taken out: the strip would change its height with every copy.
        final ProgressBar progress = new ProgressBar();
        progress.setPrefWidth(PROGRESS_WIDTH);
        progress.setMinWidth(Region.USE_PREF_SIZE); // a long name in the message is cut instead
        progress.progressProperty().bind(status.progressProperty());
        progress.visibleProperty().bind(status.progressingProperty());

        final Button cancel = new Button("Cancel");
        cancel.getStyleClass().add(Styles.SMALL);
        cancel.setMinWidth(Region.USE_PREF_SIZE);
        cancel.visibleProperty().bind(work.copyProperty().isNotNull());
        cancel.setOnAction(pressed -> work.copyProperty().get().cancel());

        final Label inTheVault = new Label();
        inTheVault.getStyleClass().add(Styles.TEXT_MUTED);
        inTheVault.setMinWidth(Region.USE_PREF_SIZE);
        inTheVault.textProperty().bind(total.map(Wording::size));

        final Region between = new Region();
        HBox.setHgrow(between, Priority.ALWAYS);
        final HBox strip = new HBox(Gaps.LARGE, message, progress, cancel, between, inTheVault);
        strip.setAlignment(Pos.CENTER_LEFT);
        strip.setPadding(new Insets(Gaps.TINY, Gaps.SMALL, Gaps.TINY, Gaps.SMALL));

        final Separator line = new Separator();
        line.setPadding(Insets.EMPTY);
        node = new VBox(line, strip);
    }

    Node node() {
        return node;
    }

    private static String message(String message, String cancelled) {
        return !cancelled.isEmpty() && message.equals("done: " + cancelled) ? "cancelled: " + cancelled : message;
    }
}
