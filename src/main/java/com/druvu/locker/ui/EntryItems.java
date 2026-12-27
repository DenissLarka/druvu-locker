package com.druvu.locker.ui;

import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.SearchText;
import com.druvu.locker.vault.Vault;
import com.druvu.locker.vault.VaultFolder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.scene.control.TreeItem;

/**
 * The entries of the vault as the items of a tree, and what a tree tells that an entry does not: where it is.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class EntryItems {

    private EntryItems() {}

    /** Everything in the vault, under an item for its top level. All folders in it are closed. */
    static TreeItem<Entry> all(Vault vault) throws IOException {
        return opened(withInside(vault, vault.root()));
    }

    /**
     * What a search finds: the entries that have the text in their name, with the folders that lead to them. A folder
     * that is found has everything in it that it has in the vault.
     */
    static TreeItem<Entry> found(TreeItem<Entry> all, SearchText search) {
        return opened(item(all.getValue(), foundInside(all, search)));
    }

    /** All items below this one, a folder before what is in it. */
    static Stream<TreeItem<Entry>> below(TreeItem<Entry> item) {
        return item.getChildren().stream().flatMap(child -> Stream.concat(Stream.of(child), below(child)));
    }

    static Optional<TreeItem<Entry>> find(TreeItem<Entry> all, UUID id) {
        return below(all).filter(item -> item.getValue().id().equals(id)).findFirst();
    }

    /** Opens the folders that are open in another tree of the same vault. */
    static void openAs(TreeItem<Entry> other, TreeItem<Entry> all) {
        final Set<UUID> open = below(other)
                .filter(TreeItem::isExpanded)
                .map(item -> item.getValue().id())
                .collect(Collectors.toSet());
        below(all).filter(item -> open.contains(item.getValue().id())).forEach(EntryItems::opened);
    }

    /** The folder that takes what the user puts at this item: a folder itself, and for a file the folder it is in. */
    static TreeItem<Entry> folderAt(TreeItem<Entry> item) {
        return item.getValue() instanceof VaultFolder ? item : item.getParent();
    }

    /** The same, as the vault knows it. */
    static VaultFolder folder(TreeItem<Entry> item) {
        return (VaultFolder) folderAt(item).getValue();
    }

    /** Whether the item is this folder, or anywhere below it. */
    static boolean isWithin(TreeItem<Entry> folder, TreeItem<Entry> item) {
        for (TreeItem<Entry> above = item; above != null; above = above.getParent()) {
            if (above == folder) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether it makes sense to move the item into the folder: it is not there yet, and it is not around the folder.
     */
    static boolean canMove(TreeItem<Entry> item, TreeItem<Entry> folder) {
        return item.getParent() != folder && !isWithin(item, folder);
    }

    private static TreeItem<Entry> withInside(Vault vault, VaultFolder folder) throws IOException {
        final List<TreeItem<Entry>> inside = new ArrayList<>();
        for (Entry entry : vault.inside(folder)) {
            inside.add(entry instanceof VaultFolder below ? withInside(vault, below) : new TreeItem<>(entry));
        }
        return item(folder, inside);
    }

    private static List<TreeItem<Entry>> foundInside(TreeItem<Entry> folder, SearchText search) {
        final List<TreeItem<Entry>> found = new ArrayList<>();
        for (TreeItem<Entry> item : folder.getChildren()) {
            if (isFound(item, search)) {
                found.add(withEverything(item, search));
            } else {
                final List<TreeItem<Entry>> inside = foundInside(item, search);
                if (!inside.isEmpty()) {
                    found.add(opened(item(item.getValue(), inside)));
                }
            }
        }
        return found;
    }

    /** A copy with all that is in it. A folder is open when it is found, or leads to something found. */
    private static TreeItem<Entry> withEverything(TreeItem<Entry> item, SearchText search) {
        final TreeItem<Entry> copy = item(
                item.getValue(),
                item.getChildren().stream()
                        .map(child -> withEverything(child, search))
                        .toList());
        copy.setExpanded(isFound(item, search) || below(item).anyMatch(each -> isFound(each, search)));
        return copy;
    }

    private static boolean isFound(TreeItem<Entry> item, SearchText search) {
        return search.isIn(item.getValue().name());
    }

    private static TreeItem<Entry> item(Entry entry, List<TreeItem<Entry>> inside) {
        final TreeItem<Entry> item = new TreeItem<>(entry);
        item.getChildren().setAll(inside);
        return item;
    }

    private static TreeItem<Entry> opened(TreeItem<Entry> item) {
        item.setExpanded(true);
        return item;
    }
}
