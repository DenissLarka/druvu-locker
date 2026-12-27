package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.locker.TestFolder;
import com.druvu.locker.vault.CopyMonitor;
import com.druvu.locker.vault.IfTaken;
import com.druvu.locker.vault.ImportPlan;
import com.druvu.locker.vault.Vault;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the life of the open vault: a lock never waits, whatever opens a vault next does. */
public class VaultKeeperTest {

    private static final char[] PASSWORD = "a password to test with".toCharArray();

    private final FxExec exec = new FxExec();
    private TestFolder folder;
    private Path location;
    private VaultKeeper keeper;

    @BeforeMethod
    public void makeAKeeper() throws IOException, InterruptedException {
        folder = TestFolder.create();
        location = folder.path().resolve("vault.locker");
        keeper = FxTestToolkit.call(this::newKeeper);
    }

    @AfterMethod(alwaysRun = true)
    public void removeTheFolder() throws IOException, InterruptedException {
        keeper.close();
        FxTestToolkit.call(() -> null); // the place is remembered on the FX thread, into this folder
        folder.close();
    }

    @Test
    public void theLastVaultIsRemembered() throws IOException, InterruptedException {
        keeper.create(location, PASSWORD);
        assertThat(FxTestToolkit.call(() -> newKeeper().lastLocation())).contains(location);

        final Path other = folder.path().resolve("other.locker");
        Vault.create(other, PASSWORD).close();
        keeper.close();
        keeper.unlock(other, PASSWORD);
        assertThat(FxTestToolkit.call(() -> newKeeper().lastLocation())).contains(other);
    }

    @Test
    public void aVaultThatDoesNotOpenIsNotRemembered() throws IOException, InterruptedException {
        Vault.create(location, PASSWORD).close();

        assertThatThrownBy(() -> keeper.unlock(location, "a guess".toCharArray()))
                .hasMessage("Wrong password");

        assertThat(FxTestToolkit.call(keeper::lastLocation)).isEmpty();
    }

    @Test
    public void afterTheCloseTheFileIsFree() throws IOException {
        keeper.create(location, PASSWORD);

        keeper.close();

        Vault.open(location, PASSWORD).close();
    }

    @Test
    public void anUnlockRightAfterALockWaitsForWhatStillRuns()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        final Vault vault = keeper.create(location, PASSWORD);
        final SlowImport slow = new SlowImport();
        final ImportPlan plan = vault.planImport(vault.root(), List.of(folder.file("letter.txt", "dear all")));
        final CompletableFuture<Void> importing =
                exec.run("import", () -> vault.importAll(plan, IfTaken.KEEP_BOTH, slow));
        assertThat(slow.started.await(10, TimeUnit.SECONDS)).isTrue();

        keeper.lock(); // returns although the import runs
        final CompletableFuture<Vault> unlocking = exec.supply("unlock", () -> keeper.unlock(location, PASSWORD));
        assertThat(importing).isNotDone();
        slow.mayEnd.countDown();

        final Vault unlocked = unlocking.get(10, TimeUnit.SECONDS);
        assertThat(importing).isCompleted();
        assertThat(unlocked.inside(unlocked.root())).hasSize(1);
    }

    private VaultKeeper newKeeper() {
        return new VaultKeeper(exec, new Prefs(folder.path().resolve("app.properties")));
    }

    /** An import that is not over before the test says so. */
    private static final class SlowImport implements CopyMonitor {

        private final CountDownLatch started = new CountDownLatch(1);
        private final CountDownLatch mayEnd = new CountDownLatch(1);

        @Override
        public void progress(double fraction) {
            // Nobody looks.
        }

        @Override
        public boolean isCancelled() {
            started.countDown();
            try {
                return !mayEnd.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                return true;
            }
        }
    }
}
