package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.FolderSize;
import com.druvu.locker.vault.VaultFile;
import com.druvu.locker.vault.VaultFolder;
import java.util.ArrayDeque;
import java.util.Deque;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TreeItem;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * What there is to know about the selected entry, with the buttons for it. While nothing is selected, it says how much
 * is in the vault and how more gets in.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class EntryDetails {

    private static final double FACT_WIDTH = 80;

    private final VaultTree tree;
    private final StackPane icon = new StackPane();
    private final Label name = new Label();
    private final GridPane facts = new GridPane(Gaps.LARGE, Gaps.SMALL);
    private final VBox ofEntry;
    private final Label total = new Label();
    private final Label invitation = Fields.hint("");
    private final VBox ofVault;
    private final StackPane node;

    /** @param buttons what can be done with the entry */
    EntryDetails(VaultTree tree, Button... buttons) {
        this.tree = tree;

        name.getStyleClass().add(Styles.TITLE_3);
        name.setWrapText(true);
        HBox.setHgrow(name, Priority.ALWAYS);
        final HBox title = new HBox(Gaps.MEDIUM, icon, name);
        title.setAlignment(Pos.CENTER_LEFT);
        facts.getColumnConstraints().add(new ColumnConstraints(FACT_WIDTH));
        ofEntry = new VBox(Gaps.LARGE, title, facts, new HBox(Gaps.SMALL, buttons));
        ofEntry.setPadding(new Insets(Gaps.EDGE));

        total.getStyleClass().add(Styles.TITLE_4);
        ofVault = Fields.group(total, invitation);
        ofVault.setAlignment(Pos.CENTER);

        ofEntry.visibleProperty()
                .bind(tree.selectedProperty().map(selected -> true).orElse(false));
        ofVault.visibleProperty().bind(ofEntry.visibleProperty().not());
        node = new StackPane(ofEntry, ofVault);

        tree.selectedProperty().addListener((observable, before, now) -> {
            if (now != null) {
                show(now);
            }
        });
        tree.totalProperty().subscribe(this::showTotal);
    }

    Node node() {
        return node;
    }

    private void show(TreeItem<Entry> item) {
        final Entry entry = item.getValue();
        name.setText(entry.name());
        facts.getChildren().clear();
        addFact("Folder", place(item.getParent()));
        switch (entry) {
            case VaultFile file -> {
                icon.getChildren().setAll(Icon.FILE.node(Icon.LARGE));
                addFact("Size", Wording.size(file.size()));
                addFact("Changed", Wording.moment(file.changed()));
                addFact("Added", Wording.moment(file.added()));
            }
            case VaultFolder folder -> {
                icon.getChildren().setAll(Icon.FOLDER.node(Icon.LARGE));
                final FolderSize size = tree.sizeOf(folder);
                addFact("Inside", Wording.files(size.files()));
                addFact("Size", Wording.size(size.bytes()));
            }
        }
    }

    private void addFact(String what, String fact) {
        final Label known = new Label(fact);
        known.setWrapText(true);
        final Label label = new Label(what);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        GridPane.setValignment(label, VPos.TOP);
        facts.addRow(facts.getRowCount(), label, known);
    }

    /** The way to a folder: "Contracts/2026". */
    private static String place(TreeItem<Entry> folder) {
        final Deque<String> names = new ArrayDeque<>();
        for (TreeItem<Entry> above = folder; above.getParent() != null; above = above.getParent()) {
            names.addFirst(above.getValue().name());
        }
        return names.isEmpty() ? "Top level" : String.join("/", names);
    }

    private void showTotal(FolderSize size) {
        final boolean hasFiles = size.files() > 0;
        total.setText(hasFiles ? Wording.size(size) : "There are no files yet");
        invitation.setText(
                hasFiles
                        ? "More files and folders can be dropped here."
                        : "Drop files or folders here, or press Import.");
    }
}
