package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.theme.ThemeManager;
import javafx.scene.layout.HeaderBar;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.testng.annotations.Test;

/** Unit test for the window's frame: the app's own title bar sits on top, in a window without the system's one. */
public class MainViewTest {

    @Test
    public void theAppsTitleBarReplacesTheSystemOne() throws InterruptedException {
        final Stage stage = FxTestToolkit.call(Stage::new);

        final MainView mainView = FxTestToolkit.call(() -> new MainView(stage, new ThemeManager()));

        assertThat(mainView.getTop()).isInstanceOf(HeaderBar.class);
        assertThat(stage.getStyle()).isEqualTo(StageStyle.EXTENDED);
    }
}
