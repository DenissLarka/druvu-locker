package com.druvu.locker.ui;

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

    private static synchronized void ensureStarted() throws InterruptedException {
        if (started) {
            return;
        }
        final CompletableFuture<Void> running = new CompletableFuture<>();
        Platform.startup(() -> running.complete(null));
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
