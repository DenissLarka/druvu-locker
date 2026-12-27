package com.druvu.locker.ui;

import atlantafx.base.theme.Tweaks;
import com.druvu.lib.fx.util.Debounce;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.FolderSize;
import com.druvu.locker.vault.SearchText;
import com.druvu.locker.vault.Vault;
import com.druvu.locker.vault.VaultFolder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * The folders and files of the vault, with a field above them that searches them by name.
 *
 * <p>It shows the vault as it was at the last {@link #refresh}. What is open and what is selected stays so over a
 * refresh, and over a search.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultTree {

    private static final Duration TYPING_PAUSE = Duration.millis(200);

    private final Vault vault;
    private final TextField search = new TextField();
    private final Debounce searching = new Debounce(TYPING_PAUSE, this::search);
    private final TreeView<Entry> rows = new TreeView<>();
    private final DropMark dropMark = new DropMark(rows);
    private final BorderPane node = new BorderPane();

    /** Everything in the vault. A search shows other items, so these remember which folders are open. */
    private TreeItem<Entry> all;

    /** Null while nothing was selected. The search may hide it, and its end brings it back. */
    private Entry selectedBeforeSearch;

    private final ReadOnlyObjectWrapper<FolderSize> total = new ReadOnlyObjectWrapper<>(this, "total");

    VaultTree(Vault vault) {
        this.vault = vault;
        all = everything();
        total.set(sizeOf(vault.root()));

        rows.setShowRoot(false);
        rows.setRoot(all);
        rows.setCellFactory(tree -> new EntryCell());
        rows.getStyleClass().add(Tweaks.EDGE_TO_EDGE);

        search.setPromptText("Search by name");
        search.textProperty().addListener((observable, before, typed) -> searchFor(before, typed));
        search.setOnKeyPressed(pressed -> {
            if (pressed.getCode() == KeyCode.ESCAPE) {
                search.clear();
            }
        });

        node.setTop(search);
        node.setCenter(new StackPane(rows, dropMark));
        BorderPane.setMargin(search, new Insets(Gaps.SMALL));
    }

    Node node() {
        return node;
    }

    /** The rows themselves, for keys and for drags. */
    TreeView<Entry> rows() {
        return rows;
    }

    DropMark dropMark() {
        return dropMark;
    }

    /** The item of the selected entry, null while nothing is selected. */
    ObservableValue<TreeItem<Entry>> selectedProperty() {
        return rows.getSelectionModel().selectedItemProperty();
    }

    Optional<Entry> selected() {
        return Optional.ofNullable(selectedProperty().getValue()).map(TreeItem::getValue);
    }

    /** Where something new goes: the selected folder, the folder of the selected file, or the top level. */
    VaultFolder selectedFolder() {
        final TreeItem<Entry> selected = selectedProperty().getValue();
        return EntryItems.folder(selected == null ? all : selected);
    }

    /** How much is in the vault. */
    ReadOnlyObjectProperty<FolderSize> totalProperty() {
        return total.getReadOnlyProperty();
    }

    FolderSize sizeOf(VaultFolder folder) {
        try {
            return vault.sizeOf(folder);
        } catch (IOException gone) { // deleted a moment ago, and still shown until the refresh
            return FolderSize.EMPTY;
        }
    }

    /** Shows the vault as it is now. What has come into it, or has a new name or content, is selected. */
    void refresh() {
        final Set<Entry> before = EntryItems.below(all).map(TreeItem::getValue).collect(Collectors.toSet());
        final TreeItem<Entry> now = everything();
        EntryItems.openAs(all, now);
        all = now;
        total.set(sizeOf(vault.root()));

        final Optional<Entry> added = EntryItems.below(all)
                .map(TreeItem::getValue)
                .filter(entry -> !before.contains(entry))
                .findFirst();
        added.or(this::selected)
                .filter(entry -> EntryItems.find(all, entry.id()).isPresent())
                .ifPresentOrElse(this::showSelected, this::showRows);
    }

    private void searchFor(String before, String typed) {
        if (before.isEmpty()) {
            selectedBeforeSearch = selected().orElse(null);
        }
        if (typed.isEmpty()) {
            searching.cancel();
            search();
        } else {
            searching.trigger();
        }
    }

    private void search() {
        final Optional<Entry> wanted = selected().or(() -> Optional.ofNullable(selectedBeforeSearch));
        showRows(); // new rows, of which none is selected
        wanted.ifPresent(this::select);
    }

    /** Shows the vault with this entry selected. A search that hides the entry ends: the user has just made it. */
    private void showSelected(Entry wanted) {
        showRows();
        select(wanted);
        if (selected().isEmpty()) {
            search.clear();
            select(wanted);
        }
    }

    /** Shows everything, or what the search finds. */
    private void showRows() {
        final SearchText text = new SearchText(search.getText());
        rows.setRoot(text.isEmpty() ? all : EntryItems.found(all, text));
    }

    /** Selects the entry when it is among the rows. */
    private void select(Entry wanted) {
        EntryItems.find(rows.getRoot(), wanted.id()).ifPresent(this::select);
    }

    private void select(TreeItem<Entry> item) {
        rows.getSelectionModel().select(item); // opens the folders around it
        rows.layout(); // or the rows of those folders are not counted yet
        // Not TreeView.scrollTo: that puts the row on top even when it can be seen already.
        if (rows.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
            flow.scrollTo(rows.getRow(item));
        }
    }

    private TreeItem<Entry> everything() {
        try {
            return EntryItems.all(vault);
        } catch (IOException impossible) { // the vault answers from memory, and no other change is running
            throw new UncheckedIOException(impossible);
        }
    }
}
