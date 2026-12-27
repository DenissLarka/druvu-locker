package com.druvu.locker.ui;

import com.druvu.lib.fx.theme.FxTheme;
import com.druvu.lib.fx.theme.ThemeManager;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import javafx.application.Platform;

/** Starts JavaFX once for all tests and runs test code on its thread; a control is always built there. */
final class FxTestToolkit {

    private static final long TIMEOUT_SECONDS = 10;

    private static boolean started;

    private FxTestToolkit() {}

    /** Runs the action on the FX thread and hands back its result; what it throws fails the test. */
    static <T> T call(Supplier<T> action) throws InterruptedException {
        ensureStarted();
        return await(CompletableFuture.supplyAsync(action, Platform::runLater));
    }

    /** Runs the action on the FX thread and waits until it is done; what it throws fails the test. */
    static void run(Runnable action) throws InterruptedException {
        call(() -> {
            action.run();
            return null;
        });
    }

    /** Waits for something that comes from work in the background; false when it does not come. */
    static boolean becomesTrue(Supplier<Boolean> condition) throws InterruptedException {
        final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (!call(condition)) {
            if (System.nanoTime() > end) {
                return false;
            }
            Thread.sleep(20);
        }
        return true;
    }

    private static synchronized void ensureStarted() throws InterruptedException {
        if (started) {
            return;
        }
        final CompletableFuture<Void> running = new CompletableFuture<>();
        Platform.startup(() -> {
            new ThemeManager().apply(FxTheme.DRUVU_LIGHT); // the kit's styles look their colours up in a theme
            running.complete(null);
        });
        await(running);
        // JavaFX cannot start twice in one JVM, so closing a test's window must not end it.
        Platform.setImplicitExit(false);
        started = true;
    }

    private static <T> T await(CompletableFuture<T> work) throws InterruptedException {
        try {
            return work.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException failed) {
            throw new AssertionError("The work on the FX thread failed", failed.getCause());
        } catch (TimeoutException late) {
            throw new AssertionError("The FX thread did not answer in " + TIMEOUT_SECONDS + " s", late);
        }
    }
}
