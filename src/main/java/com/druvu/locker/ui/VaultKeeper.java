package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.locker.vault.Vault;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;

/**
 * Keeps the one vault that is open: opens it, remembers where it is, and lets go of it on a lock.
 *
 * <p>Closing a vault waits for what still runs in it, so a lock does that in the background. The file belongs to the
 * closing vault until then; whatever opens a vault next waits for it here.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultKeeper implements Closeable {

    private final FxExec exec;
    private final LastVault lastVault;
    /** Null while locked. The key is in it, so a lock must leave no way to it. */
    private volatile Vault vault;

    private volatile CompletableFuture<Void> closing = CompletableFuture.completedFuture(null);

    VaultKeeper(FxExec exec, Prefs prefs) {
        this.exec = exec;
        this.lastVault = new LastVault(prefs);
    }

    /** Where the vault is that was open last, now or in an earlier run of the app. */
    Optional<Path> lastLocation() {
        return lastVault.location();
    }

    /** Makes a new vault and keeps it open. It takes its time, so never on the FX thread. */
    Vault create(Path location, char[] password) throws IOException {
        awaitClosing();
        return keep(Vault.create(location, password), location);
    }

    /** Opens a vault and keeps it open. It takes its time, so never on the FX thread. */
    Vault unlock(Path location, char[] password) throws IOException {
        awaitClosing();
        return keep(Vault.open(location, password), location);
    }

    /**
     * Lets go of the vault, and returns at once.
     *
     * @return done when the file is closed: whatever was still running in the vault is complete then
     */
    CompletableFuture<Void> lock() {
        final Vault locked = vault;
        if (locked != null) {
            vault = null;
            closing = exec.run("lock the vault", locked::close);
        }
        return closing;
    }

    /** Lets go of the vault, and returns when its file is closed. */
    @Override
    public void close() {
        lock();
        awaitClosing();
    }

    private Vault keep(Vault opened, Path location) {
        vault = opened;
        Platform.runLater(() -> lastVault.remember(location)); // the preferences belong to the FX thread
        return opened;
    }

    private void awaitClosing() {
        closing.exceptionally(alreadyLogged -> null).join();
    }
}
