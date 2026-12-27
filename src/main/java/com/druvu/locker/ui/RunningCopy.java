package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.ProgressRunnable;
import com.druvu.lib.fx.exec.TaskProgress;
import com.druvu.locker.vault.CopyCancelledException;
import com.druvu.locker.vault.CopyMonitor;
import java.io.IOException;
import java.util.Optional;

/**
 * A copy into the vault or out of it while it runs, and what came of it. The user may cancel it.
 *
 * @param <T> what the copy hands back
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class RunningCopy<T> implements ProgressRunnable {

    /** Which way a copy goes. */
    enum Direction {
        IMPORT("import"),
        EXPORT("export");

        private final String word;

        Direction(String word) {
            this.word = word;
        }

        String word() {
            return word;
        }
    }

    /** The copy itself. */
    @FunctionalInterface
    interface Copy<T> {
        T run(CopyMonitor monitor) throws IOException;
    }

    private final Direction direction;
    private final Copy<T> copy;
    private volatile boolean isCancelled;
    private volatile T result;

    RunningCopy(Direction direction, Copy<T> copy) {
        this.direction = direction;
        this.copy = copy;
    }

    Direction direction() {
        return direction;
    }

    /** Asks the copy to stop. It does so a moment later, unless it is complete by then. */
    void cancel() {
        isCancelled = true;
    }

    boolean isCancelled() {
        return isCancelled;
    }

    /** What the finished copy handed back. Empty when it was cancelled in time. */
    Optional<T> result() {
        return Optional.ofNullable(result);
    }

    @Override
    public void run(TaskProgress progress) throws IOException {
        try {
            result = copy.run(new CopyMonitor() {
                @Override
                public void progress(double fraction) {
                    progress.report(fraction);
                }

                @Override
                public boolean isCancelled() {
                    return isCancelled;
                }
            });
        } catch (CopyCancelledException expected) {
            // The user wanted it, so it is no failure. Thrown on, the executor would log it as one.
        }
    }
}
