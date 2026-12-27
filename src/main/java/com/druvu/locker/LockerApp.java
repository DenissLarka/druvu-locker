package com.druvu.locker;

import com.druvu.lib.fx.os.AppLogs;
import com.druvu.lib.fx.prefs.AppHome;
import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.lib.fx.prefs.WindowGeometry;
import com.druvu.lib.fx.theme.FxTheme;
import com.druvu.lib.fx.theme.ThemeManager;
import com.druvu.locker.ui.MainView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * The entry point: sets up the logs, the theme and the window, and leaves everything inside the window to
 * {@link MainView}.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class LockerApp extends Application {

    private static final AppHome HOME = AppHome.of("druvu-locker");

    private final Prefs prefs = Prefs.in(HOME);
    private final ThemeManager themeManager = new ThemeManager(prefs);
    private MainView mainView;

    public static void main(String[] args) {
        AppLogs.setUp(HOME); // first, before anything logs
        LogPrivacy.setUp();
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        themeManager.applyStored(FxTheme.DRUVU_LIGHT); // before any control exists

        stage.setTitle(MainView.APP_NAME);
        mainView = new MainView(stage, themeManager, prefs);
        stage.setScene(new Scene(mainView, 960, 640));
        WindowGeometry.install(stage, prefs);
        stage.show();
    }

    @Override
    public void stop() {
        mainView.close(); // waits, but not for long: a copy that ran was cancelled before the window closed
    }
}
