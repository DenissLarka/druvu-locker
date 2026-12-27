package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.exec.FxExec;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Parent;
import javafx.scene.control.TextField;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for a form while its work runs and after it failed. It needs a window: without one there is no focus. */
public class FormTest {

    private static final String SECOND = "Second";

    private final SimpleBooleanProperty ready = new SimpleBooleanProperty(true);
    private CountDownLatch working;
    private AtomicInteger started;
    private ScreenDriver screen;

    @BeforeMethod
    public void openTheForm() throws InterruptedException {
        working = new CountDownLatch(1);
        started = new AtomicInteger();
        screen = ScreenDriver.of(() -> (Parent) formThatFails().node());
        screen.openWindow();
    }

    @AfterMethod
    public void closeTheForm() throws InterruptedException {
        working.countDown();
        screen.closeWindow();
    }

    @Test
    public void nothingCanBeChangedOrStartedTwiceWhileItWorks() throws InterruptedException {
        screen.press("Do it");

        assertThat(screen.canPress("Doing it...")).isFalse();
        assertThat(screen.canType(SECOND)).isFalse();
        screen.press("Doing it...");
        working.countDown();
        screen.awaitLabel("It failed");
        assertThat(started).hasValue(1);
        assertThat(screen.canPress("Do it")).isTrue();
    }

    @Test
    public void afterAFailureTheCursorIsWhereItWas() throws InterruptedException {
        screen.goTo(SECOND);

        screen.press("Do it");
        screen.awaitLeaving(SECOND);
        working.countDown();
        screen.awaitLabel("It failed");

        assertThat(screen.isAt(SECOND)).isTrue();
    }

    private FormScreen formThatFails() {
        final FormScreen form = new FormScreen(new FxExec(), "A form", Form.NARROW);
        form.add(Fields.labelled("First", new TextField()));
        form.add(Fields.labelled(SECOND, new TextField()));
        form.addAction("Do it", "Doing it...", ready, () -> form.run("fail", this::failWhenTold, result -> {}));
        return form;
    }

    private Void failWhenTold() throws IOException, InterruptedException {
        started.incrementAndGet();
        if (!working.await(10, TimeUnit.SECONDS)) {
            throw new IOException("Nobody told it to fail");
        }
        throw new IOException("It failed");
    }
}
