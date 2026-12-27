package com.druvu.locker.ui;

import com.druvu.lib.fx.prefs.Prefs;
import java.io.UncheckedIOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Remembers where the vault is that was opened last, for the next start of the app. FX thread only, like {@link Prefs}.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class LastVault {

    private static final System.Logger LOG = System.getLogger(LastVault.class.getName());
    private static final String LOCATION = "vault.location";

    private final Prefs prefs;

    LastVault(Prefs prefs) {
        this.prefs = prefs;
    }

    /** Empty when no vault was opened yet. The file may be gone, or on a disk that is not there now. */
    Optional<Path> location() {
        final String stored = prefs.get(LOCATION, "");
        try {
            return stored.isBlank() ? Optional.empty() : Optional.of(Path.of(stored));
        } catch (InvalidPathException notWrittenByTheApp) {
            return Optional.empty();
        }
    }

    void remember(Path location) {
        try {
            prefs.put(LOCATION, location.toString());
        } catch (UncheckedIOException failed) {
            // The next start has to be told where the vault is: no reason not to open it now.
            LOG.log(System.Logger.Level.WARNING, "The place of the vault could not be remembered", failed);
        }
    }
}
