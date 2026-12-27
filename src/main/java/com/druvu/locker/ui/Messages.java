package com.druvu.locker.ui;

import com.druvu.lib.fx.notify.Notifications;
import com.druvu.lib.fx.notify.Notifications.Level;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * What the open vault tells and asks over the window: news as toasts, failures and questions as dialogs.
 *
 * <p>When the screen leaves the window, all of it goes, and every other dialog or menu over the window with it. The
 * vault is locked then: what stays would show the names in it, and go on with a vault that is closed.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class Messages {

    private static final Duration READING_TIME = Duration.seconds(8);

    private final Node screen;
    /** Null until there is news: before that the screen may not be in a window yet. */
    private Notifications toasts;

    Messages(Node screen) {
        this.screen = screen;
        screen.sceneProperty().addListener((observable, before, now) -> {
            if (now == null) {
                closeAll(before);
            }
        });
    }

    /** Whether the screen is in the window. When it is not, the vault is locked and there is nothing to tell. */
    boolean isShown() {
        return screen.getScene() != null;
    }

    /** The window under the dialogs. */
    Window window() {
        return screen.getScene().getWindow();
    }

    /** Tells news that nobody has to answer. */
    void tell(String news) {
        if (toasts == null) {
            toasts = new Notifications(window());
        }
        toasts.show(news, Level.INFO, READING_TIME);
    }

    /** @param work what failed, as in "import Photos" */
    void tellFailure(String work, Throwable failure) {
        new Question<Void>(MainView.APP_NAME, "Could not " + work, "OK")
                .explained(FailureText.of(failure))
                .tell(window());
    }

    <A> Optional<A> ask(Question<A> question) {
        return question.ask(window());
    }

    /** Whether a dialog is open over the window. */
    boolean isAsking() {
        return Window.getWindows().stream().anyMatch(open -> open instanceof Stage && open != window());
    }

    private void closeAll(Scene before) {
        if (toasts != null) {
            toasts.close();
        }
        List.copyOf(Window.getWindows()).stream()
                .filter(window -> window != before.getWindow())
                .forEach(Window::hide);
    }
}
