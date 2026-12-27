package com.druvu.locker.ui;

import com.druvu.lib.fx.bus.FxBus;
import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.lib.fx.status.StatusBarModel;
import com.druvu.lib.fx.theme.ThemeManager;
import com.druvu.lib.fx.titlebar.TitleBar;
import com.druvu.locker.vault.Vault;
import java.io.Closeable;
import java.nio.file.Path;
import java.time.Duration;
import java.time.InstantSource;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/**
 * Everything inside the window: the title bar on top, the screen of the moment below it. It decides which screen that
 * is: a vault is made or unlocked, then it is open, then it is locked again.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class MainView extends BorderPane implements Closeable {

    public static final String APP_NAME = "Druvu Locker";

    private static final String MINUTES_UNTIL_LOCK = "lock.after.minutes";
    private static final int DEFAULT_MINUTES_UNTIL_LOCK = 10;

    private final Stage stage;
    private final ThemeManager themeManager;
    private final FxBus bus = new FxBus();
    /** Never closed: that would interrupt a thread that works on the vault, and Java then closes the vault's file. */
    private final FxExec exec = new FxExec(bus);

    private final StatusBarModel status = new StatusBarModel(bus);
    private final VaultKeeper keeper;
    private final IdleLock idleLock;
    private Screen screen;

    /** Builds the view for a window that has not been shown yet: the title bar changes the window's style. */
    public MainView(Stage stage, ThemeManager themeManager, Prefs prefs) {
        this(stage, themeManager, prefs, InstantSource.system());
    }

    /** @param clock tells how long nobody has used the app */
    MainView(Stage stage, ThemeManager themeManager, Prefs prefs, InstantSource clock) {
        this.stage = stage;
        this.themeManager = themeManager;
        this.keeper = new VaultKeeper(exec, prefs);
        this.idleLock = new IdleLock(
                Duration.ofMinutes(prefs.getInt(MINUTES_UNTIL_LOCK, DEFAULT_MINUTES_UNTIL_LOCK)),
                clock,
                () -> screen.isBusy(),
                this::lockNow);

        stage.addEventHandler(WindowEvent.WINDOW_SHOWN, shown -> tellScreenThatItIsShown());
        stage.addEventHandler(WindowEvent.WINDOW_CLOSE_REQUEST, closing -> {
            closing.consume(); // the window goes once the vault is closed
            if (screen.askToLeave()) {
                quit();
            }
        });
        showLocked();
    }

    /** Closes the vault, and waits until it is. The view is not used after it. */
    @Override
    public void close() {
        idleLock.stop();
        keeper.close();
    }

    private void showLocked() {
        keeper.lastLocation().ifPresentOrElse(this::showUnlock, this::showCreate);
    }

    private void showCreate() {
        show(new CreateScreen(exec, keeper, this::showVault, this::openAnother));
    }

    private void showUnlock(Path location) {
        show(new UnlockScreen(exec, keeper, location, this::showVault, this::openAnother, this::showCreate));
    }

    private void openAnother() {
        DiskChooser.existingVault(stage).ifPresent(this::showUnlock);
    }

    private void showVault(Vault vault) {
        show(new VaultScreen(vault, exec, status, this::lock));
        idleLock.start();
        if (vault.isOlderSave()) {
            OlderSaveDialog.show(stage);
        }
    }

    /** The user wants it, so something that still runs is ended only after a yes. */
    void lock() {
        if (screen.askToLeave()) {
            lockNow();
        }
    }

    /**
     * The vault may still be at work, for some time when it is made compact: the user sees that the app is not gone.
     */
    private void quit() {
        idleLock.stop();
        final Node waiting = new StackPane(Fields.hint("Closing the vault..."));
        show(() -> waiting);
        keeper.lock().whenComplete((closed, failure) -> Platform.runLater(stage::close));
    }

    private void lockNow() {
        idleLock.stop();
        keeper.lock();
        showLocked(); // the dialogs and menus over the vault go with its screen
    }

    /** Puts the screen in the place of the one before. */
    void show(Screen next) {
        screen = next;
        setTop(TitleBar.builder(stage)
                .title(APP_NAME)
                .left(next.titleBarLeft().toArray(Node[]::new))
                .right(next.titleBarRight().toArray(Node[]::new))
                .followTheme(themeManager)
                .build());
        setCenter(next.node());
        if (stage.isShowing()) { // the first screen waits for the window
            tellScreenThatItIsShown();
        }
    }

    private void tellScreenThatItIsShown() {
        applyCss(); // only this puts the content of a scroll pane into the window, where it can take the cursor
        screen.shown();
    }
}
