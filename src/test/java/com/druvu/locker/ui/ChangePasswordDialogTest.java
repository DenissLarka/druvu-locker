package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.locker.TestFolder;
import com.druvu.locker.sealedfile.WrongPasswordException;
import com.druvu.locker.vault.Vault;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.layout.Pane;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the password change: which password opens the vault afterwards, and what is told when it fails. */
public class ChangePasswordDialogTest {

    private static final String OLD = "a password to test with";
    private static final String NEW = "another password to test with";
    private static final String CHANGE = "Change password";

    private TestFolder folder;
    private Path location;
    private Vault vault;
    private CompletableFuture<Void> changed;
    private ScreenDriver window;
    private ScreenDriver dialog;

    @BeforeMethod
    public void openTheDialog() throws IOException, InterruptedException {
        folder = TestFolder.create();
        location = folder.path().resolve("vault.locker");
        vault = Vault.create(location, OLD.toCharArray());
        changed = new CompletableFuture<>();
        window = ScreenDriver.of(Pane::new);
        window.openWindow();
        FxTestToolkit.run(() -> ChangePasswordDialog.show(
                window.root().getScene().getWindow(), new FxExec(), vault, () -> changed.complete(null)));
        dialog = window.awaitDialog();
    }

    @AfterMethod(alwaysRun = true)
    public void closeAll() throws IOException, InterruptedException {
        ScreenDriver.closeAllWindows();
        vault.close();
        folder.close();
    }

    @Test
    public void onlyTheNewPasswordOpensTheVaultAfterwards()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        typePasswords(OLD);
        dialog.press(CHANGE);
        changed.get(10, TimeUnit.SECONDS);
        assertThat(window.hasDialog()).isFalse();

        vault.close();
        assertThatThrownBy(() -> Vault.open(location, OLD.toCharArray())).isInstanceOf(WrongPasswordException.class);
        Vault.open(location, NEW.toCharArray()).close();
    }

    @Test
    public void allThreeFieldsAreNeeded() throws InterruptedException {
        assertThat(dialog.isAt("Current password")).isTrue();
        assertThat(dialog.canPress(CHANGE)).isFalse();

        typePasswords("");
        assertThat(dialog.canPress(CHANGE)).isFalse();

        dialog.type("Current password", OLD);
        assertThat(dialog.canPress(CHANGE)).isTrue();
    }

    @Test
    public void aWrongCurrentPasswordChangesNothing() throws IOException, InterruptedException {
        typePasswords("a guess");
        dialog.click(CHANGE);

        dialog.awaitLabel("Wrong password");
        assertThat(dialog.isAt("Current password")).isTrue();
        assertThat(changed).isNotDone();
        vault.close();
        Vault.open(location, OLD.toCharArray()).close();
    }

    /** Whether the new password reached the disk before it failed, nobody can tell. */
    @Test
    public void afterAFailureOfTheDiskTheUserIsToldToTryBothPasswords() throws IOException, InterruptedException {
        vault.close(); // every write fails from here on
        typePasswords(OLD);
        dialog.press(CHANGE);

        dialog.awaitLabelWith("try the new one");
        assertThat(changed).isNotDone();
    }

    private void typePasswords(String current) throws InterruptedException {
        dialog.type("Current password", current);
        dialog.type("New password", NEW);
        dialog.type("New password again", NEW);
    }
}
