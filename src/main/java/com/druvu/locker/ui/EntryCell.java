package com.druvu.locker.ui;

import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.VaultFolder;
import javafx.scene.Node;
import javafx.scene.control.TreeCell;

/**
 * A row of the tree: the icon of a folder, of an open folder or of a file, and the name.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class EntryCell extends TreeCell<Entry> {

    private final Node folder = Icon.FOLDER.node(Icon.SMALL);
    private final Node openFolder = Icon.OPEN_FOLDER.node(Icon.SMALL);
    private final Node file = Icon.FILE.node(Icon.SMALL);

    EntryCell() {
        // The tree does not update a row when its folder opens or closes, so the icon follows the item itself.
        graphicProperty()
                .bind(treeItemProperty()
                        .flatMap(item -> item.expandedProperty().map(isOpen -> icon(item.getValue(), isOpen))));
        setOnMousePressed(pressed -> {
            if (isEmpty()) { // the empty space stands for the top level, which has no row to select
                getTreeView().getSelectionModel().clearSelection();
            }
        });
    }

    @Override
    protected void updateItem(Entry entry, boolean isEmpty) {
        super.updateItem(entry, isEmpty);
        setText(isEmpty || entry == null ? null : entry.name());
    }

    private Node icon(Entry entry, boolean isOpen) {
        if (entry instanceof VaultFolder) {
            return isOpen ? openFolder : folder;
        }
        return file;
    }
}
