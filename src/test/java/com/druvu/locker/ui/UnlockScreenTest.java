package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.locker.TestFolder;
import com.druvu.locker.vault.Vault;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.Parent;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the screen that asks for the password. It has a window: without one there is no cursor. */
public class UnlockScreenTest {

    private static final String PASSWORD = "a password to test with";
    private static final String UNLOCK = "Unlock";
    private static final String FIELD = "Password";
    private static final String NEW = "New vault...";

    private final AtomicInteger newWanted = new AtomicInteger();
    private final AtomicInteger anotherWanted = new AtomicInteger();
    private TestFolder folder;
    private Path location;
    private CompletableFuture<Vault> unlocked;
    private ScreenDriver screen;

    @BeforeMethod
    public void makeAVault() throws IOException {
        folder = TestFolder.create();
        location = folder.path().resolve("vault.locker");
        Vault.create(location, PASSWORD.toCharArray()).close();
        unlocked = new CompletableFuture<>();
        newWanted.set(0);
        anotherWanted.set(0);
    }

    @AfterMethod(alwaysRun = true)
    public void closeAll() throws IOException, InterruptedException {
        ScreenDriver.closeAllWindows();
        folder.close();
    }

    @Test
    public void itSaysWhichVaultAndWaitsForThePassword() throws InterruptedException {
        openTheScreen();

        assertThat(screen.labels()).contains(HomePath.shown(location));
        assertThat(screen.isAt(FIELD)).isTrue();
        assertThat(screen.canPress(UNLOCK)).isFalse();

        screen.press("Open another vault...");
        assertThat(anotherWanted).hasValue(1);
        screen.press(NEW); // also with a vault there: its password may be forgotten, or its key stolen
        assertThat(newWanted).hasValue(1);
    }

    @Test
    public void theRightPasswordOpensTheVault()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        openTheScreen();

        screen.type(FIELD, PASSWORD);
        screen.click(UNLOCK);

        unlocked.get(10, TimeUnit.SECONDS).close();
    }

    @Test
    public void theNextPasswordIsTypedOverAWrongOne() throws InterruptedException {
        openTheScreen();

        screen.type(FIELD, "a guess");
        screen.click(UNLOCK);

        screen.awaitLabel("Wrong password");
        assertThat(screen.isAt(FIELD)).isTrue();
        assertThat(screen.selected(FIELD)).isEqualTo("a guess");
        assertThat(unlocked).isNotDone();
    }

    @Test
    public void aMissingFileIsToldBeforeAnythingIsTyped() throws IOException, InterruptedException {
        Files.delete(location);
        openTheScreen();

        screen.awaitLabel("There is no file " + HomePath.shown(location));
    }

    @Test
    public void aFileThatIsBackCanBeUnlocked()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        final Path away = folder.path().resolve("away");
        Files.move(location, away);
        openTheScreen();
        screen.type(FIELD, PASSWORD);

        screen.press(UNLOCK);
        screen.awaitButton(UNLOCK);
        final String missing = "There is no file " + HomePath.shown(location);
        screen.awaitLabel(missing);
        assertThat(screen.labels()).containsOnlyOnce(missing);

        Files.move(away, location);
        screen.press(UNLOCK);

        unlocked.get(10, TimeUnit.SECONDS).close();
        assertThat(screen.labels()).doesNotContain(missing);
    }

    private void openTheScreen() throws InterruptedException {
        final CompletableFuture<UnlockScreen> built = new CompletableFuture<>();
        screen = ScreenDriver.of(() -> {
            final FxExec exec = new FxExec();
            final VaultKeeper keeper =
                    new VaultKeeper(exec, new Prefs(folder.path().resolve("app.properties")));
            built.complete(new UnlockScreen(
                    exec,
                    keeper,
                    location,
                    unlocked::complete,
                    anotherWanted::incrementAndGet,
                    newWanted::incrementAndGet));
            return (Parent) built.join().node();
        });
        screen.openWindow();
        FxTestToolkit.run(() -> built.join().shown());
    }
}
