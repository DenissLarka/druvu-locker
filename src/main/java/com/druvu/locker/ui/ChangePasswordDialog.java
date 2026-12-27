package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.locker.sealedfile.VaultException;
import com.druvu.locker.vault.Vault;
import java.io.IOException;
import javafx.scene.control.PasswordField;
import javafx.stage.Window;

/**
 * Changes the password of the open vault.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class ChangePasswordDialog {

    private ChangePasswordDialog() {}

    /** @param onChanged runs on the FX thread once the new password is in the vault */
    static void show(Window owner, FxExec exec, Vault vault, Runnable onChanged) {
        final PasswordField current = new PasswordField();
        final NewPassword next = new NewPassword(
                "New password", "Older copies of the vault, a backup for example, still open with the old password.");

        final FormDialog form = new FormDialog(exec, owner, "Change password", Form.WIDE);
        form.add(Fields.labelled("Current password", current));
        form.add(next.node());
        form.addAction(
                "Change password",
                "Changing...",
                current.textProperty().isNotEmpty().and(next.completeProperty()),
                () -> {
                    current.requestFocus(); // a failure brings the cursor back here: only this one can be wrong
                    final char[] typed = current.getText().toCharArray();
                    final char[] chosen = next.password();
                    form.run("change the password", () -> change(vault, typed, chosen), changed -> onChanged.run());
                });
        form.show();
    }

    private static Void change(Vault vault, char[] current, char[] next) throws IOException {
        try {
            vault.changePassword(current, next);
            return null;
        } catch (VaultException refused) {
            throw refused; // before anything was written
        } catch (IOException failed) {
            // The disk may have taken the new password before it failed.
            throw new IOException(
                    FailureText.of(failed) + ". If the vault no longer opens with the old password, try the new one.",
                    failed);
        }
    }
}
