package com.druvu.locker.ui;

import com.druvu.lib.fx.theme.ThemeManager;
import com.druvu.lib.fx.titlebar.TitleBar;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

/**
 * Everything inside the window: the title bar on top, the screen of the moment below it.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class MainView extends BorderPane {

    public static final String APP_NAME = "Druvu Locker";

    /** Builds the view for a window that has not been shown yet: the title bar changes the window's style. */
    public MainView(Stage stage, ThemeManager themeManager) {
        setTop(TitleBar.builder(stage).title(APP_NAME).followTheme(themeManager).build());
        setCenter(new Label("No vault is open"));
    }
}
