package com.druvu.locker.ui;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.scene.input.InputEvent;
import javafx.stage.Window;

/**
 * Locks the vault when nobody has used the app for a time. Use is every key, mouse move, scroll and drag in any window
 * of the app. While the app is busy for the user, the time does not run.
 *
 * <p>It looks at the wall clock every few seconds. A timer for the whole time would stand still while the computer
 * sleeps, and leave the vault open after hours.
 *
 * <p>FX thread only.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class IdleLock {

    private static final long SECONDS_BETWEEN_CHECKS = 2;

    private final Duration limit;
    private final InstantSource clock;
    private final BooleanSupplier isBusy;
    private final Runnable lock;

    private final EventHandler<InputEvent> onInput = this::used;
    private final ListChangeListener<Window> onWindows = this::listenToNewWindows;
    /** Null while the time does not run. */
    private ScheduledExecutorService checks;

    private Instant lastUse;

    /**
     * @param limit how long the app may be left alone; zero or less is for ever
     * @param isBusy whether something runs that the user waits for
     * @param lock runs when the time is over, once for every {@link #start}
     */
    IdleLock(Duration limit, InstantSource clock, BooleanSupplier isBusy, Runnable lock) {
        this.limit = limit;
        this.clock = clock;
        this.isBusy = isBusy;
        this.lock = lock;
    }

    /** From now on the time runs. */
    void start() {
        if (!limit.isPositive()) {
            return;
        }
        lastUse = clock.instant();
        Window.getWindows().forEach(this::listenTo);
        Window.getWindows().addListener(onWindows);
        // Not a JavaFX timer: those run with the pulse of the screen, which may be switched off.
        checks = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().factory());
        checks.scheduleWithFixedDelay(
                () -> Platform.runLater(this::check), SECONDS_BETWEEN_CHECKS, SECONDS_BETWEEN_CHECKS, TimeUnit.SECONDS);
    }

    void stop() {
        if (checks != null) {
            checks.shutdownNow();
            checks = null;
            Window.getWindows().removeListener(onWindows);
            Window.getWindows().forEach(window -> window.removeEventFilter(InputEvent.ANY, onInput));
        }
    }

    /** Locks if the time is over. */
    void check() {
        if (!isRunning()) {
            return; // a check that was on its way when the time was stopped
        }
        if (isBusy.getAsBoolean()) {
            lastUse = clock.instant();
        } else if (!clock.instant().isBefore(lastUse.plus(limit))) {
            stop();
            lock.run();
        }
    }

    private void used(InputEvent input) {
        check(); // first: this may be the key that woke the computer after hours
        if (isRunning()) {
            lastUse = clock.instant();
        } else {
            input.consume(); // it was meant for something that is locked now
        }
    }

    private boolean isRunning() {
        return checks != null;
    }

    private void listenToNewWindows(ListChangeListener.Change<? extends Window> change) {
        while (change.next()) {
            change.getAddedSubList().forEach(this::listenTo);
        }
    }

    private void listenTo(Window window) {
        window.addEventFilter(InputEvent.ANY, onInput); // before anything in the window can consume it
    }
}
