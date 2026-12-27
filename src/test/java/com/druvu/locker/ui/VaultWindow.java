package com.druvu.locker.ui;

import com.druvu.lib.fx.bus.FxBus;
import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.status.StatusBarModel;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.VaultFolder;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;

/**
 * The screen of an open vault in a window, its part of the title bar above it. What a test cannot do as a user does it,
 * with the choosers of the system or with the mouse, starts here where that ends.
 *
 * @param lockPressed how often "Lock" was pressed
 */
record VaultWindow(VaultScreen screen, BorderPane frame, ScreenDriver user, AtomicInteger lockPressed)
        implements AutoCloseable {

    /** Puts the screen into a window that is open already, as after an unlock. */
    static VaultWindow of(TestVault vault) throws InterruptedException {
        final AtomicInteger lockPressed = new AtomicInteger();
        final BorderPane frame = FxTestToolkit.call(BorderPane::new);
        final ScreenDriver user = ScreenDriver.of(() -> frame);
        user.openWindow();
        final VaultScreen screen = FxTestToolkit.call(() -> {
            final FxBus bus = new FxBus();
            final VaultScreen built = new VaultScreen(
                    vault.vault(), new FxExec(bus), new StatusBarModel(bus), lockPressed::incrementAndGet);
            final HBox titleBar = new HBox();
            titleBar.getChildren().addAll(built.titleBarLeft());
            titleBar.getChildren().addAll(built.titleBarRight());
            frame.setTop(titleBar);
            frame.setCenter(built.node());
            built.shown();
            return built;
        });
        return new VaultWindow(screen, frame, user, lockPressed);
    }

    /** Files from the disk were chosen for this folder, or dropped on it. */
    void importInto(VaultFolder folder, Path... files) throws InterruptedException {
        FxTestToolkit.run(() -> screen.copies().importInto(folder, List.of(files)));
    }

    /** A folder was chosen for the export. */
    void exportTo(Path directory, Entry entry) throws InterruptedException {
        FxTestToolkit.run(() -> screen.copies().exportTo(directory, entry));
    }

    /** The entry was dropped on the folder. */
    void move(Entry entry, VaultFolder folder) throws InterruptedException {
        FxTestToolkit.run(() -> screen.actions().move(entry, folder));
    }

    /** What the window does with the screen of a vault that is locked. */
    void takeTheScreenOut() throws InterruptedException {
        FxTestToolkit.run(() -> frame.setCenter(null));
    }

    @Override
    public void close() throws InterruptedException {
        takeTheScreenOut();
        user.closeWindow();
    }
}
