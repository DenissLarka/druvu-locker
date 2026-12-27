package com.druvu.locker.ui;

import static javafx.scene.input.MouseButton.NONE;
import static javafx.scene.input.MouseEvent.MOUSE_MOVED;
import static javafx.scene.input.ScrollEvent.SCROLL;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.DragEvent;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for the lock after a time without use. The clock is the test's own, so nothing here waits for it. */
public class IdleLockTest {

    private static final Duration LIMIT = Duration.ofMinutes(10);
    private static final Duration ALMOST = LIMIT.minusSeconds(1);
    private static final Duration A_SECOND = Duration.ofSeconds(1);

    private final AtomicBoolean busy = new AtomicBoolean();
    private final AtomicInteger locks = new AtomicInteger();
    private TestClock clock;
    private IdleLock idleLock;

    @BeforeMethod
    public void start() throws InterruptedException {
        busy.set(false);
        locks.set(0);
        clock = new TestClock();
        startWith(LIMIT);
    }

    @AfterMethod(alwaysRun = true)
    public void stop() throws InterruptedException {
        FxTestToolkit.run(() -> idleLock.stop());
        ScreenDriver.closeAllWindows();
    }

    @Test
    public void itLocksOnceWhenTheTimeIsOver() throws InterruptedException {
        assertThat(isLockedAfter(ALMOST)).isFalse();
        assertThat(isLockedAfter(A_SECOND)).isTrue();

        isLockedAfter(LIMIT);
        assertThat(locks).hasValue(1);
    }

    @Test
    public void itLooksAtTheClockByItself() throws InterruptedException {
        FxTestToolkit.run(() -> clock.goOn(LIMIT));

        assertThat(FxTestToolkit.becomesTrue(() -> locks.get() == 1)).isTrue();
    }

    @Test(dataProvider = "uses")
    public void everyUseStartsTheTimeAgain(InputEvent use) throws InterruptedException {
        final TextField field = openWindowWithField(); // a window that was not there at the start
        assertThat(isLockedAfter(ALMOST)).isFalse();

        send(use, field);

        assertThat(isLockedAfter(ALMOST)).isFalse();
        assertThat(isLockedAfter(A_SECOND)).isTrue();
    }

    @DataProvider
    public Object[][] uses() {
        return new Object[][] {{key()}, {mouseMove()}, {scroll()}, {drag()}};
    }

    @Test
    public void theTimeStartsAgainWhenTheWorkIsDone() throws InterruptedException {
        busy.set(true);
        assertThat(isLockedAfter(LIMIT.multipliedBy(3))).isFalse();

        busy.set(false);

        assertThat(isLockedAfter(ALMOST)).isFalse();
        assertThat(isLockedAfter(A_SECOND)).isTrue();
    }

    /** The computer slept, and no check has come before the key that woke it. */
    @Test
    public void theFirstKeyAfterASleepLocksAndDoesNothingElse() throws InterruptedException {
        final TextField field = openWindowWithField();
        final AtomicInteger arrived = new AtomicInteger();
        FxTestToolkit.run(() -> {
            field.addEventHandler(KeyEvent.KEY_PRESSED, key -> arrived.incrementAndGet());
            clock.goOn(Duration.ofHours(1));
        });

        send(key(), field);

        assertThat(locks).hasValue(1);
        assertThat(arrived).hasValue(0);
    }

    @Test
    public void zeroIsNever() throws InterruptedException {
        stop();
        startWith(Duration.ZERO);

        assertThat(isLockedAfter(Duration.ofDays(1_000))).isFalse();
    }

    @Test
    public void aStoppedOneNeverLocks() throws InterruptedException {
        stop();

        assertThat(isLockedAfter(LIMIT)).isFalse();
    }

    private void startWith(Duration limit) throws InterruptedException {
        idleLock = FxTestToolkit.call(() -> {
            final IdleLock started = new IdleLock(limit, clock, busy::get, locks::incrementAndGet);
            started.start();
            return started;
        });
    }

    private boolean isLockedAfter(Duration time) throws InterruptedException {
        return FxTestToolkit.call(() -> {
            clock.goOn(time);
            idleLock.check();
            return locks.get() > 0;
        });
    }

    private static TextField openWindowWithField() throws InterruptedException {
        return FxTestToolkit.call(() -> {
            final TextField field = new TextField();
            final Stage window = new Stage();
            window.setScene(new Scene(field));
            window.show();
            return field;
        });
    }

    private static void send(InputEvent use, TextField field) throws InterruptedException {
        FxTestToolkit.run(() -> Event.fireEvent(field, use));
    }

    private static KeyEvent key() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SHIFT, true, false, false, false);
    }

    private static MouseEvent mouseMove() {
        final boolean no = false;
        return new MouseEvent(MOUSE_MOVED, 0, 0, 0, 0, NONE, 0, no, no, no, no, no, no, no, no, no, no, null);
    }

    private static ScrollEvent scroll() {
        final boolean no = false;
        return new ScrollEvent(SCROLL, 0, 0, 0, 0, no, no, no, no, no, no, 0, 9, 0, 9, null, 0, null, 0, 0, null);
    }

    private static DragEvent drag() {
        return new DragEvent(DragEvent.DRAG_OVER, null, 0, 0, 0, 0, null, null, null, null);
    }
}
