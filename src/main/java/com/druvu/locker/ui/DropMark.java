package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.locker.vault.Entry;
import java.util.List;
import javafx.geometry.Bounds;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.Region;

/**
 * Shows where a drop goes: the theme's accent colour, thin, over the row of a folder and the rows of what is in it.
 *
 * <p>It lies over the rows because their own colours are the theme's business, not ours.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class DropMark extends Region {

    private static final double THIN = 0.2;

    private final TreeView<Entry> rows;

    /** @param rows the tree that this lies over, with the same place and size */
    DropMark(TreeView<Entry> rows) {
        this.rows = rows;
        getStyleClass().add(Styles.BG_ACCENT_EMPHASIS);
        setOpacity(THIN);
        setMouseTransparent(true);
        setManaged(false); // it takes its place from the rows
        setVisible(false);
    }

    /** @param folder an item of the tree; the one for the top level stands for the whole tree */
    void show(TreeItem<Entry> folder) {
        double top = 0;
        double bottom = rows.getHeight();
        if (folder != rows.getRoot()) {
            final List<Bounds> inside = rows.lookupAll(".tree-cell").stream()
                    .map(EntryCell.class::cast)
                    .filter(row -> row.isVisible() && !row.isEmpty())
                    .filter(row -> EntryItems.isWithin(folder, row.getTreeItem()))
                    .map(row -> rows.sceneToLocal(row.localToScene(row.getLayoutBounds())))
                    .toList();
            top = Math.max(
                    top, inside.stream().mapToDouble(Bounds::getMinY).min().orElse(top));
            bottom = Math.min(
                    bottom, inside.stream().mapToDouble(Bounds::getMaxY).max().orElse(top));
        }
        resizeRelocate(0, top, rows.getWidth(), bottom - top);
        setVisible(true);
    }

    void hide() {
        setVisible(false);
    }
}
