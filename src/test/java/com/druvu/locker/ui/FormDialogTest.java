package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.exec.FxExec;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Window;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for a form in a dialog: it stays until its work is done, and always shows all of its text. */
public class FormDialogTest {

    private static final String DO_IT = "Do it";
    private static final String DOING_IT = "Doing it...";

    /** What the work gives back, or why it fails. */
    private CompletableFuture<String> work;

    private CompletableFuture<String> handedOver;
    private AtomicInteger started;
    private ScreenDriver window;
    private ScreenDriver dialog;

    @BeforeMethod
    public void openTheDialog() throws InterruptedException {
        work = new CompletableFuture<>();
        handedOver = new CompletableFuture<>();
        started = new AtomicInteger();
        window = ScreenDriver.of(Pane::new);
        window.openWindow();
        FxTestToolkit.run(() -> newDialog().show());
        dialog = window.awaitDialog();
    }

    @AfterMethod(alwaysRun = true)
    public void closeAll() throws InterruptedException {
        work.complete("too late");
        ScreenDriver.closeAllWindows();
    }

    @Test
    public void theCursorStartsInTheFirstField() throws InterruptedException {
        assertThat(dialog.isAt("First")).isTrue();
    }

    @Test
    public void itClosesWhenTheWorkIsDone() throws InterruptedException, ExecutionException, TimeoutException {
        dialog.press(DO_IT);
        work.complete("the result");

        assertThat(handedOver.get(10, TimeUnit.SECONDS)).isEqualTo("the result");
        assertThat(window.hasDialog()).isFalse();
    }

    @Test
    public void afterAFailureItStaysForTheNextTry() throws InterruptedException {
        dialog.press(DO_IT);
        work.completeExceptionally(new IOException("It failed"));

        dialog.awaitLabel("It failed");
        assertThat(window.hasDialog()).isTrue();
        assertThat(dialog.canPress(DO_IT)).isTrue();
        assertThat(handedOver).isNotDone();
    }

    @Test
    public void nothingStartsTwice() throws InterruptedException {
        dialog.pressKey(KeyCode.ENTER);
        dialog.awaitButton(DOING_IT);

        dialog.press(DOING_IT);
        dialog.pressKey(KeyCode.ENTER);

        work.completeExceptionally(new IOException("It failed"));
        dialog.awaitLabel("It failed");
        assertThat(started).hasValue(1);
    }

    @Test
    public void nothingClosesItWhileItWorks() throws InterruptedException {
        dialog.press(DO_IT);

        assertThat(dialog.canPress("Cancel")).isFalse();
        dialog.pressKey(KeyCode.ESCAPE);
        assertThat(window.hasDialog()).as("after Escape").isTrue();
        dialog.askToClose();
        assertThat(window.hasDialog()).as("after the close button").isTrue();
    }

    @Test
    public void theUserCanGiveUp() throws InterruptedException {
        dialog.press("Cancel");

        assertThat(window.hasDialog()).isFalse();
        assertThat(started).hasValue(0);
    }

    @Test
    public void theCloseButtonGivesUpToo() throws InterruptedException {
        dialog.askToClose();

        assertThat(window.hasDialog()).isFalse();
    }

    @Test
    public void itIsHighEnoughForALongReason() throws InterruptedException {
        final String reason = "It failed for a reason that takes a lot of words. ".repeat(8);
        assertThat(FxTestToolkit.becomesTrue(this::showsAllOfItself)).isTrue();

        dialog.press(DO_IT);
        work.completeExceptionally(new IOException(reason));

        dialog.awaitLabel(reason);
        assertThat(FxTestToolkit.becomesTrue(this::showsAllOfItself)).isTrue();
    }

    private boolean showsAllOfItself() {
        final Region pane = (Region) dialog.root();
        return pane.getScene().getHeight() >= pane.prefHeight(pane.getScene().getWidth());
    }

    private FormDialog newDialog() {
        final Window owner = window.root().getScene().getWindow();
        final FormDialog form = new FormDialog(new FxExec(), owner, "A question", Form.WIDE);
        form.add(Fields.labelled("First", new TextField()));
        form.add(Fields.hint("A text that is too long for one line of the dialog, so it goes on in the next one."));
        form.addAction(
                DO_IT,
                DOING_IT,
                new SimpleBooleanProperty(true),
                () -> form.run("wait for the test", this::waitForTheTest, handedOver::complete));
        return form;
    }

    private String waitForTheTest() throws IOException, InterruptedException, TimeoutException {
        started.incrementAndGet();
        try {
            return work.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException failed) {
            throw new IOException(failed.getCause().getMessage(), failed);
        }
    }
}
