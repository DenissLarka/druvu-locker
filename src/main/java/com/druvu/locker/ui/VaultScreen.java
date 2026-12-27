package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.status.StatusBarModel;
import com.druvu.locker.vault.Vault;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.util.Subscription;

/**
 * The open vault: its folders and files, and what can be done with them.
 *
 * <p>Here the parts are put together. {@link VaultTree} shows what is in the vault, {@link EntryDetails} the entry that
 * is selected in it, {@link VaultStatusBar} what runs. {@link VaultActions} and {@link VaultCopies} do what the user
 * wants, one thing at a time through {@link VaultWork}.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultScreen implements Screen {

    private static final double SHARE_OF_THE_TREE = 0.32;

    private final StatusBarModel status;
    private final BorderPane node = new BorderPane();
    private final Messages messages = new Messages(node);
    private final VaultWork work;
    private final VaultTree tree;
    private final VaultActions actions;
    private final VaultCopies copies;
    private final List<Node> titleBarLeft;
    private final List<Node> titleBarRight;

    /**
     * @param status follows the work of the executor
     * @param onLock the user wants to lock the vault; whoever shows this screen does it
     */
    VaultScreen(Vault vault, FxExec exec, StatusBarModel status, Runnable onLock) {
        this.status = status;
        work = new VaultWork(exec, messages);
        tree = new VaultTree(vault);
        actions = new VaultActions(vault, exec, work, messages, tree);
        copies = new VaultCopies(vault, work, messages, tree);

        final Button lock = new Button("Lock");
        lock.setOnAction(pressed -> onLock.run());
        titleBarLeft = List.of(
                menu("Import", item("Files...", copies::importFiles), item("Folder...", copies::importFolder)),
                button("New folder", actions::addFolder));
        titleBarRight = List.of(
                menu(
                        "Vault",
                        item("Change password...", actions::changePassword),
                        item("Compact now", actions::compact)),
                lock);

        final EntryDetails details = new EntryDetails(
                tree,
                button("Export...", copies::export, Styles.ACCENT),
                button("Rename", actions::rename),
                button("Delete", actions::delete, Styles.DANGER, Styles.BUTTON_OUTLINED));
        tree.rows().setOnKeyPressed(this::keyPressed);
        EntryDrag.install(tree, details.node(), work, actions, copies);

        final SplitPane parts = new SplitPane(tree.node(), details.node());
        parts.setDividerPositions(SHARE_OF_THE_TREE);
        SplitPane.setResizableWithParent(tree.node(), false); // a wider window is room for the details
        node.setCenter(parts);
        node.setBottom(new VaultStatusBar(status, work, tree.totalProperty()).node());
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public List<Node> titleBarLeft() {
        return titleBarLeft;
    }

    @Override
    public List<Node> titleBarRight() {
        return titleBarRight;
    }

    @Override
    public void shown() {
        node.applyCss(); // a split pane takes its parts in with its style: before that the tree cannot have the focus
        tree.rows().requestFocus();
    }

    /** The status bar model sees the work of the dialogs too. */
    @Override
    public boolean isBusy() {
        return status.busyProperty().get();
    }

    @Override
    public boolean askToLeave() {
        final RunningCopy<?> copy = work.copyProperty().get();
        if (copy == null || copy.isCancelled()) {
            return true; // the vault waits for what is short before it closes
        }
        final Question<Boolean> question = new Question<Boolean>(
                        MainView.APP_NAME, "An " + copy.direction().word() + " is running", "Keep going")
                .explained("Nothing is copied when it is cancelled.")
                .answer("Cancel it", true);
        final Subscription untilItEnds = work.copyProperty().subscribe(now -> {
            if (now != copy) {
                question.takeBack();
            }
        });
        final boolean isCancelled = messages.ask(question).isPresent();
        untilItEnds.unsubscribe();
        if (isCancelled) {
            copy.cancel();
        }
        return isCancelled || work.copyProperty().get() != copy;
    }

    /** For tests, which cannot drag something with the mouse. */
    VaultActions actions() {
        return actions;
    }

    /** For tests, which cannot use the file choosers of the system. */
    VaultCopies copies() {
        return copies;
    }

    private void keyPressed(KeyEvent pressed) {
        switch (pressed.getCode()) {
            case DELETE, BACK_SPACE -> { // a Mac has the second one where it says "delete"
                if (!work.busyProperty().get()) {
                    actions.delete();
                }
            }
            default -> {}
        }
    }

    /** A button that starts something on the vault, one thing at a time. */
    private Button button(String text, Runnable action, String... styleClasses) {
        final Button button = new Button(text);
        button.getStyleClass().addAll(styleClasses);
        button.setOnAction(pressed -> start(action));
        button.disableProperty().bind(work.busyProperty());
        return button;
    }

    private MenuButton menu(String text, MenuItem... items) {
        final MenuButton menu = new MenuButton(text, null, items);
        menu.disableProperty().bind(work.busyProperty());
        return menu;
    }

    private MenuItem item(String text, Runnable action) {
        final MenuItem item = new MenuItem(text);
        item.setOnAction(pressed -> start(action));
        return item;
    }

    /** From the tree: a button that has the focus is disabled in a moment, and the focus would go on to "Lock". */
    private void start(Runnable action) {
        tree.rows().requestFocus();
        action.run();
    }
}
