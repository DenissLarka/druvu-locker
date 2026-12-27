package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.exec.ThrowingRunnable;
import com.druvu.locker.ui.RunningCopy.Copy;
import com.druvu.locker.ui.RunningCopy.Direction;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;

/**
 * The work on the open vault, one thing at a time and in the background. A failure is told to the user here, so whoever
 * starts something only says what happens when it is done. A form in a dialog runs its own work, see {@link Form}:
 * while it is open, nothing behind it can be used.
 *
 * <p>Once the vault is locked nothing starts any more, and nothing is told of what was still running.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultWork {

    private final FxExec exec;
    private final Messages messages;
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper(this, "busy", false);
    private final ReadOnlyObjectWrapper<RunningCopy<?>> copy = new ReadOnlyObjectWrapper<>(this, "copy");
    private final ReadOnlyStringWrapper cancelled = new ReadOnlyStringWrapper(this, "cancelled", "");

    VaultWork(FxExec exec, Messages messages) {
        this.exec = exec;
        this.messages = messages;
    }

    /** Whether something runs. All that would start something else is disabled then. */
    ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** The copy that runs, null while there is none. */
    ReadOnlyObjectProperty<RunningCopy<?>> copyProperty() {
        return copy.getReadOnlyProperty();
    }

    /** The title of the last copy when the user cancelled it, otherwise empty. The executor takes it for done. */
    ReadOnlyStringProperty cancelledProperty() {
        return cancelled.getReadOnlyProperty();
    }

    /**
     * Runs something short.
     *
     * @param title what it does, as in "delete notes.md": it is read after "running:", "done:" and "Could not"
     * @param onDone gets the result on the FX thread
     */
    <T> void run(String title, Callable<T> work, Consumer<? super T> onDone) {
        if (canStart()) {
            follow(title, exec.supply(title, work), onDone);
        }
    }

    /** Runs something short that hands nothing back. */
    void run(String title, ThrowingRunnable work, Runnable onDone) {
        if (canStart()) {
            follow(title, exec.run(title, work), done -> onDone.run());
        }
    }

    /**
     * Runs a copy, which shows its progress and can be cancelled.
     *
     * @param name what is copied
     * @param onDone gets the result on the FX thread, when the copy was not cancelled
     */
    <T> void copy(Direction direction, String name, Copy<T> work, Consumer<? super T> onDone) {
        if (canStart()) {
            final RunningCopy<T> running = new RunningCopy<>(direction, work);
            final String title = direction.word() + " " + name;
            copy.set(running);
            follow(
                    title,
                    exec.run(title, running),
                    done -> running.result().ifPresentOrElse(onDone, () -> {
                        cancelled.set(title);
                        messages.tell("The " + direction.word() + " was cancelled. Nothing was copied.");
                    }));
        }
    }

    /**
     * Whether something can start now. While a question stands, its answer has to be free to start what it is about.
     */
    boolean canStart() {
        return !busy.get() && messages.isShown() && !messages.isAsking();
    }

    private <T> void follow(String title, CompletableFuture<T> running, Consumer<? super T> onDone) {
        busy.set(true);
        cancelled.set("");
        // Not whenCompleteAsync: the future would keep to itself what onDone throws.
        running.whenComplete((result, failure) -> Platform.runLater(() -> {
            busy.set(false);
            copy.set(null);
            if (!messages.isShown()) {
                return;
            }
            if (failure == null) {
                onDone.accept(result);
            } else {
                messages.tellFailure(title, failure);
            }
        }));
    }
}
