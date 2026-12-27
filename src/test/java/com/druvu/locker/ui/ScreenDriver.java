package com.druvu.locker.ui;

import com.druvu.locker.vault.Entry;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Uses a screen the way a user does: finds a field by its label, or by the text that is in it while it is empty, and a
 * button by its text.
 */
final class ScreenDriver {

    private final Parent screen;

    private ScreenDriver(Parent screen) {
        this.screen = screen;
    }

    /** Builds the screen on the FX thread and lays it out, without a window. */
    static ScreenDriver of(Supplier<Parent> building) throws InterruptedException {
        return FxTestToolkit.call(() -> {
            final Parent screen = building.get();
            new Scene(screen, 960, 600);
            screen.applyCss();
            screen.layout();
            return new ScreenDriver(screen);
        });
    }

    /** Builds the screen on the FX thread and opens a window with it, the way the app starts. */
    static ScreenDriver inWindow(Stage stage, Supplier<Parent> building) throws InterruptedException {
        return FxTestToolkit.call(() -> {
            final Parent screen = building.get();
            stage.setScene(new Scene(screen, 960, 640));
            stage.show();
            return new ScreenDriver(screen);
        });
    }

    /** The end of a test: a window that stays open would be found by the next one. */
    static void closeAllWindows() throws InterruptedException {
        FxTestToolkit.run(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
    }

    Parent root() {
        return screen;
    }

    void openWindow() throws InterruptedException {
        FxTestToolkit.run(() -> {
            final Stage stage = new Stage();
            stage.setScene(screen.getScene());
            stage.show();
        });
    }

    void closeWindow() throws InterruptedException {
        FxTestToolkit.run(() -> screen.getScene().getWindow().hide());
    }

    /** What the window's own close button does, and Cmd+Q on a Mac. */
    void askToClose() throws InterruptedException {
        FxTestToolkit.run(() -> {
            final Window window = screen.getScene().getWindow();
            Event.fireEvent(window, new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
        });
    }

    /** Presses a button that asks something in a dialog, and hands back the dialog. */
    ScreenDriver pressForDialog(String button) throws InterruptedException {
        // Not waited for: a dialog keeps the press until it is answered.
        Platform.runLater(() -> button(button).fire());
        return awaitDialog();
    }

    /** Waits for a dialog over the window. */
    ScreenDriver awaitDialog() throws InterruptedException {
        await(() -> dialogs().findAny().isPresent());
        return FxTestToolkit.call(() ->
                new ScreenDriver(dialogs().findAny().orElseThrow().getScene().getRoot()));
    }

    boolean hasDialog() throws InterruptedException {
        return FxTestToolkit.call(() -> dialogs().findAny().isPresent());
    }

    /** Presses a key where the cursor is. */
    void pressKey(KeyCode key) throws InterruptedException {
        FxTestToolkit.run(() -> {
            final Node focused = screen.getScene().getFocusOwner();
            final EventTarget target = focused == null ? screen.getScene() : focused;
            Event.fireEvent(target, keyPress(key));
        });
    }

    void type(String label, String text) throws InterruptedException {
        FxTestToolkit.run(() -> field(label).setText(text));
    }

    String typed(String label) throws InterruptedException {
        return FxTestToolkit.call(() -> field(label).getText());
    }

    /** Puts the cursor into the field. */
    void goTo(String label) throws InterruptedException {
        FxTestToolkit.run(() -> field(label).requestFocus());
    }

    boolean isAt(String label) throws InterruptedException {
        return FxTestToolkit.call(() -> screen.getScene().getFocusOwner() == field(label));
    }

    /** The part of the field that the next letter replaces. */
    String selected(String label) throws InterruptedException {
        return FxTestToolkit.call(() -> field(label).getSelectedText());
    }

    boolean canType(String label) throws InterruptedException {
        return FxTestToolkit.call(() -> !field(label).isDisabled());
    }

    void press(String button) throws InterruptedException {
        FxTestToolkit.run(() -> {
            button(button).fire(); // does nothing while the button is disabled
        });
    }

    /** Presses it with the mouse, which takes the cursor out of the field it was in. */
    void click(String button) throws InterruptedException {
        FxTestToolkit.run(() -> {
            button(button).requestFocus();
            button(button).fire();
        });
    }

    boolean hasButton(String text) throws InterruptedException {
        return FxTestToolkit.call(() -> isThere(text));
    }

    boolean canPress(String button) throws InterruptedException {
        return FxTestToolkit.call(() -> !button(button).isDisabled());
    }

    void openMenu(String menu) throws InterruptedException {
        FxTestToolkit.run(() -> menu(menu).show());
    }

    boolean canOpenMenu(String menu) throws InterruptedException {
        return FxTestToolkit.call(() -> !menu(menu).isDisabled());
    }

    void choose(String menu, String item) throws InterruptedException {
        FxTestToolkit.run(() -> {
            menu(menu).requestFocus(); // the mouse does that too
            menu(menu).getItems().stream()
                    .filter(each -> each.getText().equals(item))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("The menu has no " + item))
                    .fire();
        });
    }

    /** Waits until the button can be pressed. */
    void awaitCanPress(String text) throws InterruptedException {
        await(() -> !button(text).isDisabled());
    }

    /** The text of the button that Enter presses. */
    String defaultButton() throws InterruptedException {
        return FxTestToolkit.call(() -> all(Button.class)
                .filter(Button::isDefaultButton)
                .map(Button::getText)
                .collect(Collectors.joining(", ")));
    }

    List<String> buttons() throws InterruptedException {
        return FxTestToolkit.call(() -> all(Button.class)
                .filter(ScreenDriver::isSeen)
                .map(Button::getText)
                .toList());
    }

    /** Every text field that can be seen and holds the text in a readable form. */
    boolean shows(String text) throws InterruptedException {
        return FxTestToolkit.call(() -> all(TextField.class)
                .anyMatch(field -> field.isVisible()
                        && field.getClass() == TextField.class
                        && field.getText().equals(text)));
    }

    /** The texts of all labels that can be seen. */
    List<String> labels() throws InterruptedException {
        return FxTestToolkit.call(() ->
                all(Label.class).filter(Node::isVisible).map(Label::getText).toList());
    }

    /** Waits for a text that comes from work in the background. */
    void awaitLabel(String text) throws InterruptedException {
        await(() -> all(Label.class)
                .anyMatch(label -> label.isVisible() && label.getText().equals(text)));
    }

    /** Waits for a text that has this in it. */
    void awaitLabelWith(String part) throws InterruptedException {
        await(() -> all(Label.class)
                .anyMatch(label -> label.isVisible() && label.getText().contains(part)));
    }

    /** Waits until the cursor is no longer in the field. */
    void awaitLeaving(String label) throws InterruptedException {
        await(() -> screen.getScene().getFocusOwner() != field(label));
    }

    /** Waits for a screen or a state with this button. */
    void awaitButton(String text) throws InterruptedException {
        await(() -> isThere(text));
    }

    /** Waits until something says how far it is. */
    void awaitProgress() throws InterruptedException {
        await(() -> all(ProgressBar.class).anyMatch(bar -> bar.isVisible() && bar.getProgress() >= 0));
    }

    /** Waits for a toast over the window. */
    void awaitToast(String text) throws InterruptedException {
        await(() -> Window.getWindows().stream()
                .filter(PopupWindow.class::isInstance)
                .flatMap(toasts -> below(toasts.getScene().getRoot()))
                .anyMatch(node -> node instanceof Label label && label.getText().equals(text)));
    }

    /** The names in the rows of the tree, two spaces before a name for each folder around it. */
    List<String> rows() throws InterruptedException {
        return FxTestToolkit.call(this::rowsNow);
    }

    void awaitRows(String... names) throws InterruptedException {
        await(() -> rowsNow().equals(List.of(names)));
    }

    /** The name in the selected row, or nothing. */
    String selectedRow() throws InterruptedException {
        return FxTestToolkit.call(this::selectedRowNow);
    }

    void awaitSelectedRow(String name) throws InterruptedException {
        await(() -> selectedRowNow().equals(name));
    }

    void selectRow(String name) throws InterruptedException {
        FxTestToolkit.run(() -> tree().getSelectionModel().select(row(name)));
    }

    /** Presses the mouse in the empty space under the rows. */
    void clickUnderTheRows() throws InterruptedException {
        FxTestToolkit.run(() -> {
            screen.layout(); // a test may be faster than the next frame
            final Node empty = below(tree())
                    .filter(node -> node instanceof TreeCell<?> cell && cell.isVisible() && cell.isEmpty())
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("The rows fill the tree"));
            Event.fireEvent(
                    empty,
                    new MouseEvent(
                            MouseEvent.MOUSE_PRESSED,
                            1,
                            1,
                            1,
                            1,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            true,
                            false,
                            true,
                            null));
        });
    }

    void openRow(String name) throws InterruptedException {
        FxTestToolkit.run(() -> row(name).setExpanded(true));
    }

    void pressKeyInTree(KeyCode key) {
        Platform.runLater(() -> Event.fireEvent(tree(), keyPress(key))); // it may ask something, like a button
    }

    /** Whether the keyboard is with the tree. */
    boolean isInTree() throws InterruptedException {
        return FxTestToolkit.call(() -> screen.getScene().getFocusOwner() == tree());
    }

    /** Whether the row is among those that can be seen without scrolling. */
    boolean canSeeRow(String name) throws InterruptedException {
        return FxTestToolkit.call(() -> {
            final TreeView<Entry> tree = tree();
            screen.layout();
            return below(tree)
                    .filter(node -> node instanceof TreeCell<?> cell && name.equals(cell.getText()))
                    .map(cell -> tree.sceneToLocal(cell.localToScene(cell.getLayoutBounds())))
                    .anyMatch(place -> place.getMinY() >= -1 && place.getMaxY() <= tree.getHeight() + 1);
        });
    }

    private void await(Supplier<Boolean> condition) throws InterruptedException {
        if (!FxTestToolkit.becomesTrue(condition)) {
            throw new AssertionError("Waited in vain, the screen says " + labels());
        }
    }

    private TextField field(String label) {
        final Stream<TextField> labelled = all(Label.class)
                .filter(each -> each.getText().equals(label))
                .map(each -> (TextField) each.getLabelFor());
        final Stream<TextField> prompting = all(TextField.class).filter(each -> label.equals(each.getPromptText()));
        return Stream.concat(labelled, prompting)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No field is called " + label));
    }

    private boolean isThere(String button) {
        return all(Button.class).anyMatch(each -> each.getText().equals(button));
    }

    private Button button(String text) {
        return all(Button.class)
                .filter(each -> each.getText().equals(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No button says " + text));
    }

    private <T extends Node> Stream<T> all(Class<T> type) {
        return below(screen).filter(type::isInstance).map(type::cast);
    }

    private static Stream<Node> below(Node node) {
        return node instanceof Parent parent
                ? Stream.concat(
                        Stream.of(node),
                        parent.getChildrenUnmodifiable().stream().flatMap(ScreenDriver::below))
                : Stream.of(node);
    }

    private Stream<Stage> dialogs() {
        final Window window = screen.getScene().getWindow();
        return Window.getWindows().stream()
                .filter(Stage.class::isInstance)
                .map(Stage.class::cast)
                .filter(stage -> stage.getOwner() == window);
    }

    private MenuButton menu(String text) {
        return all(MenuButton.class)
                .filter(each -> each.getText().equals(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No menu says " + text));
    }

    private List<String> rowsNow() {
        final TreeView<Entry> tree = tree();
        return IntStream.range(0, tree.getExpandedItemCount())
                .mapToObj(tree::getTreeItem)
                .map(item -> "  ".repeat(tree.getTreeItemLevel(item) - 1)
                        + item.getValue().name())
                .toList();
    }

    private String selectedRowNow() {
        final TreeItem<Entry> selected = tree().getSelectionModel().getSelectedItem();
        return selected == null ? "" : selected.getValue().name();
    }

    private TreeItem<Entry> row(String name) {
        return EntryItems.below(tree().getRoot())
                .filter(item -> item.getValue().name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No row says " + name));
    }

    @SuppressWarnings("unchecked") // the only tree on a screen
    private TreeView<Entry> tree() {
        return all(TreeView.class).findFirst().orElseThrow();
    }

    private static KeyEvent keyPress(KeyCode key) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false);
    }

    /** With everything around it: a part of a hidden box says of itself that it is visible. */
    private static boolean isSeen(Node node) {
        return node == null || node.isVisible() && isSeen(node.getParent());
    }
}
