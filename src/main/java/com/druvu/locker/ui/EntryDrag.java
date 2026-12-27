package com.druvu.locker.ui;

import com.druvu.lib.fx.util.Debounce;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.VaultFolder;
import java.io.File;
import java.util.Map;
import java.util.Optional;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.DataFormat;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.util.Duration;

/**
 * What the mouse drags over the open vault: an entry of the tree moves to another folder, files from the system are
 * imported.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class EntryDrag {

    /** Tells the system that something is dragged. Other apps can read it, so it says no more than that. */
    private static final DataFormat ENTRY = new DataFormat("application/x-druvu-locker-entry");

    /** How long a drag rests on a closed folder before the folder opens. */
    private static final Duration REST = Duration.millis(700);

    private final TreeView<Entry> rows;
    private final DropMark mark;
    private final VaultWork work;
    private final VaultActions actions;
    private final VaultCopies copies;
    private final Debounce resting = new Debounce(REST, this::openTarget);

    /** The entry that is dragged. Null while there is none, and while files from the system are dragged. */
    private TreeItem<Entry> dragged;
    /** The folder that a drop would go into now, or null. */
    private TreeItem<Entry> target;

    private EntryDrag(VaultTree tree, VaultWork work, VaultActions actions, VaultCopies copies) {
        this.rows = tree.rows();
        this.mark = tree.dropMark();
        this.work = work;
        this.actions = actions;
        this.copies = copies;
    }

    /** @param besideTheTree takes files too: they go to the top level */
    static void install(VaultTree tree, Node besideTheTree, VaultWork work, VaultActions actions, VaultCopies copies) {
        final EntryDrag drag = new EntryDrag(tree, work, actions, copies);
        drag.followOverTheTree();
        drag.followBeside(besideTheTree);
    }

    private void followOverTheTree() {
        rows.setOnDragDetected(this::start);
        rows.setOnDragDone(done -> dragged = null);
        rows.setOnDragOver(drag -> offer(drag, folderUnder(drag.getTarget())));
        rows.setOnDragDropped(drag -> take(drag, folderUnder(drag.getTarget())));
        rows.setOnDragExited(drag -> leave());
    }

    private void followBeside(Node node) {
        node.setOnDragOver(drag -> {
            if (dragged == null) {
                offer(drag, rows.getRoot());
            }
        });
        node.setOnDragDropped(drag -> take(drag, rows.getRoot()));
        node.setOnDragExited(drag -> leave());
    }

    private void start(MouseEvent detected) {
        rowUnder(detected.getTarget()).filter(row -> work.canStart()).ifPresent(row -> {
            dragged = row.getTreeItem();
            final Dragboard board = rows.startDragAndDrop(TransferMode.MOVE);
            board.setContent(Map.of(ENTRY, row.getItem().id().toString()));
            board.setDragView(row.snapshot(null, null));
            detected.consume();
        });
    }

    private void offer(DragEvent drag, TreeItem<Entry> folder) {
        if (!canTake(drag.getDragboard(), folder)) {
            leave();
            return;
        }
        drag.acceptTransferModes(dragged == null ? TransferMode.COPY : TransferMode.MOVE);
        drag.consume();
        mark.show(folder);
        if (folder != target) {
            target = folder;
            resting.trigger();
        }
    }

    private void take(DragEvent drag, TreeItem<Entry> folder) {
        final Dragboard board = drag.getDragboard();
        final boolean isTaken = canTake(board, folder);
        if (isTaken) {
            rows.requestFocus();
            final VaultFolder into = EntryItems.folder(folder);
            if (dragged == null) {
                copies.importInto(
                        into, board.getFiles().stream().map(File::toPath).toList());
            } else {
                actions.move(dragged.getValue(), into);
            }
        }
        leave();
        drag.setDropCompleted(isTaken);
        drag.consume();
    }

    private void leave() {
        target = null;
        resting.cancel();
        mark.hide();
    }

    private void openTarget() {
        target.setExpanded(true);
    }

    private boolean canTake(Dragboard board, TreeItem<Entry> folder) {
        return work.canStart() && (dragged == null ? board.hasFiles() : EntryItems.canMove(dragged, folder));
    }

    /** The folder for a drop at this place. The empty space under the rows stands for the top level. */
    private TreeItem<Entry> folderUnder(EventTarget place) {
        return rowUnder(place)
                .map(EntryCell::getTreeItem)
                .map(EntryItems::folderAt)
                .orElse(rows.getRoot());
    }

    private static Optional<EntryCell> rowUnder(EventTarget place) {
        for (Node node = (Node) place; node != null; node = node.getParent()) {
            if (node instanceof EntryCell row) {
                return Optional.of(row).filter(found -> !found.isEmpty());
            }
        }
        return Optional.empty();
    }
}
