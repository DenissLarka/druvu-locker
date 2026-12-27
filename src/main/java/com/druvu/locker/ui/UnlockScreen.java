package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.util.FxThreads;
import com.druvu.locker.vault.Vault;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.PasswordField;

/**
 * Asks for the password of a vault. The vault may be on a disk that is not there now: then the screen says so, and the
 * password works as soon as the disk is back.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class UnlockScreen implements Screen {

    private final FormScreen form;
    private final PasswordField password = new PasswordField();
    private final VaultKeeper keeper;
    private final Path location;
    private final Consumer<Vault> onUnlocked;

    /**
     * @param onUnlocked gets the open vault, on the FX thread
     * @param onOpenAnother the user wants to unlock another vault
     * @param onNew the user wants to make a new vault; offered while there is no file at the location
     */
    UnlockScreen(
            FxExec exec,
            VaultKeeper keeper,
            Path location,
            Consumer<Vault> onUnlocked,
            Runnable onOpenAnother,
            Runnable onNew) {
        this.keeper = keeper;
        this.location = location;
        this.onUnlocked = onUnlocked;

        form = new FormScreen(exec, "Unlock", Form.NARROW);
        form.add(Fields.hint(HomePath.shown(location)));
        form.add(Fields.labelled("Password", password));
        form.addAction("Unlock", "Unlocking...", password.textProperty().isNotEmpty(), this::unlock);
        form.addWayOut("Open another vault...", onOpenAnother);
        // In the background: a network disk that does not answer would stop the lock with the vault still on the
        // screen.
        exec.supply("look for the vault", () -> Files.notExists(location))
                .thenAcceptAsync(
                        isMissing -> {
                            if (isMissing) {
                                form.tellProblem(FailureText.of(new NoSuchFileException(location.toString())));
                                form.addWayOut("New vault...", onNew);
                            }
                        },
                        FxThreads.fxExecutor());
    }

    @Override
    public Node node() {
        return form.node();
    }

    @Override
    public void shown() {
        password.requestFocus();
    }

    private void unlock() {
        // A failure brings the cursor back to where it is now, not to the button. JavaFX then selects the text, so the
        // next password is typed over the wrong one.
        password.requestFocus();
        final char[] typed = password.getText().toCharArray();
        form.run("unlock the vault", () -> keeper.unlock(location, typed), onUnlocked);
    }
}
