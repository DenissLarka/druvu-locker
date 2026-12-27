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

/** Unit test for the first screen: it makes a vault, or says why it cannot. */
public class CreateScreenTest {

    private static final String PASSWORD = "a password to test with";
    private static final String CREATE = "Create vault";
    private static final String LOCATION = "Where it goes";

    private final AtomicInteger existingWanted = new AtomicInteger();
    private TestFolder folder;
    private CompletableFuture<Vault> created;
    private ScreenDriver screen;

    @BeforeMethod
    public void openTheScreen() throws IOException, InterruptedException {
        folder = TestFolder.create();
        created = new CompletableFuture<>();
        screen = ScreenDriver.of(() -> (Parent) newScreen().node());
    }

    @AfterMethod
    public void removeTheFolder() throws IOException {
        folder.close();
    }

    @Test
    public void theHomeFolderIsOffered() throws InterruptedException {
        assertThat(screen.typed(LOCATION)).isEqualTo(HomePath.shown(CreateScreen.offeredIn(HomePath.of(""))));
    }

    @Test
    public void aPlaceThatIsTakenIsNotOffered() throws IOException {
        assertThat(CreateScreen.offeredIn(folder.path())).hasFileName("vault.locker");

        folder.file("vault.locker", "a vault");
        folder.file("vault (2).locker", "another one");

        assertThat(CreateScreen.offeredIn(folder.path())).hasFileName("vault (3).locker");
    }

    @Test
    public void nothingIsMadeBeforeThereIsAPlaceAndAPassword() throws InterruptedException {
        assertThat(screen.canPress(CREATE)).isFalse();

        typePassword();
        assertThat(screen.canPress(CREATE)).isTrue();

        screen.type(LOCATION, " ");
        assertThat(screen.canPress(CREATE)).isFalse();
    }

    @Test
    public void theNewVaultOpensWithThePassword()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        final Path location = folder.path().resolve("new.locker");
        screen.type(LOCATION, location.toString());
        typePassword();

        screen.press(CREATE);

        created.get(10, TimeUnit.SECONDS).close();
        Vault.open(location, PASSWORD.toCharArray()).close();
    }

    @Test
    public void aFileThatIsThereIsLeftAlone() throws IOException, InterruptedException {
        final Path taken = folder.file("taken.locker", "something else");
        screen.type(LOCATION, taken.toString());
        typePassword();

        screen.press(CREATE);

        screen.awaitLabel("There is a file already: " + HomePath.shown(taken));
        assertThat(Files.readString(taken)).isEqualTo("something else");
        assertThat(created).isNotDone();
        assertThat(screen.canPress(CREATE)).isTrue();
    }

    @Test
    public void aMissingFolderIsNamed() throws InterruptedException {
        final Path missing = folder.path().resolve("missing");
        screen.type(LOCATION, missing.resolve("new.locker").toString());
        typePassword();

        screen.press(CREATE);

        screen.awaitLabel("There is no folder " + HomePath.shown(missing));
    }

    @Test
    public void whoHasAVaultCanGoToIt() throws InterruptedException {
        existingWanted.set(0);

        screen.press("Open an existing vault...");

        assertThat(existingWanted).hasValue(1);
    }

    private CreateScreen newScreen() {
        final FxExec exec = new FxExec();
        final Prefs prefs = new Prefs(folder.path().resolve("app.properties"));
        return new CreateScreen(exec, new VaultKeeper(exec, prefs), created::complete, existingWanted::incrementAndGet);
    }

    private void typePassword() throws InterruptedException {
        screen.type("Password", PASSWORD);
        screen.type("Password again", PASSWORD);
    }
}
