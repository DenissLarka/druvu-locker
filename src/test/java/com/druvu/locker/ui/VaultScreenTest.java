package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.locker.TestLog;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.VaultFolder;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the open vault while a copy runs, and for its end: a cancel, a wish to leave, a lock. */
public class VaultScreenTest {

    private TestVault vault;
    private VaultWindow window;
    private ScreenDriver user;

    @BeforeMethod
    public void openAVault() throws IOException, InterruptedException {
        vault = TestVault.with("Contracts/lease.pdf", "notes.md");
        window = VaultWindow.of(vault);
        user = window.user();
    }

    @AfterMethod(alwaysRun = true)
    public void closeIt() throws IOException, InterruptedException {
        window.close();
        vault.close();
    }

    @Test
    public void theKeyboardIsWithTheTreeFromTheStart() throws InterruptedException {
        assertThat(user.isInTree()).isTrue();
    }

    @Test
    public void nothingElseStartsWhileACopyRuns() throws IOException, InterruptedException {
        user.selectRow("notes.md");
        assertThat(isBusy()).isFalse();

        startALongImport();

        assertThat(isBusy()).isTrue();
        assertThat(user.canOpenMenu("Import")).isFalse();
        assertThat(user.canOpenMenu("Vault")).isFalse();
        for (String button : List.of("New folder", "Export...", "Rename", "Delete")) {
            assertThat(user.canPress(button)).as(button).isFalse();
        }
        user.pressKeyInTree(KeyCode.DELETE);
        window.move(vault.entry("notes.md"), vault.folder("Contracts"));
        assertThat(user.hasDialog()).isFalse();

        user.type("Search by name", "lease");
        user.awaitRows("Contracts", "  lease.pdf");
        assertThat(user.canPress("Lock")).isTrue();

        user.press("Cancel");
        user.awaitToast("The import was cancelled. Nothing was copied.");
        assertThat(user.canPress("New folder")).isTrue();
        assertThat(vault.names(vault.root())).containsExactly("Contracts", "notes.md");
    }

    @Test
    public void aCancelledCopyIsNoFailure() throws IOException, InterruptedException {
        try (TestLog log = TestLog.listen()) {
            startALongImport();
            user.press("Cancel");
            user.awaitLabel("cancelled: import film.mov");

            assertThat(log.entries()).isEmpty();
        }

        assertThat(user.hasDialog()).isFalse();
        assertThat(user.buttons()).doesNotContain("Cancel");
    }

    @Test
    public void theScreenAsksBeforeItIsLeftDuringACopy()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        assertThat(FxTestToolkit.call(window.screen()::askToLeave)).isTrue();
        startALongImport();

        final CompletableFuture<Boolean> first = askToLeave();
        final ScreenDriver question = user.awaitDialog();
        assertThat(question.labels()).contains("An import is running");
        assertThat(question.defaultButton()).isEqualTo("Keep going");
        question.press("Keep going");
        assertThat(first.get(10, TimeUnit.SECONDS)).isFalse();
        assertThat(isBusy()).isTrue();

        final CompletableFuture<Boolean> second = askToLeave();
        user.awaitDialog().press("Cancel it");
        assertThat(second.get(10, TimeUnit.SECONDS)).isTrue();
        user.awaitLabel("cancelled: import film.mov");
    }

    @Test
    public void theQuestionGoesWhenTheCopyEndsBeforeTheAnswer()
            throws IOException, InterruptedException, ExecutionException, TimeoutException {
        final Path file = vault.disk().file("a second.bin", "");
        try (RandomAccessFile sparse = new RandomAccessFile(file.toFile(), "rw")) {
            sparse.setLength(400_000_000);
        }
        window.importInto(vault.root(), file);
        user.awaitProgress();

        final CompletableFuture<Boolean> mayLeave = askToLeave();

        assertThat(mayLeave.get(20, TimeUnit.SECONDS)).isTrue();
        assertThat(user.hasDialog()).isFalse();
        assertThat(vault.names(vault.root())).contains("a second.bin");
    }

    @Test
    public void nothingIsDroppedWhileAQuestionStands() throws IOException, InterruptedException {
        window.importInto(vault.root(), vault.disk().file("again/notes.md", "again"));
        final ScreenDriver question = user.awaitDialog();

        window.importInto(vault.root(), vault.disk().file("other.txt", "other"));
        question.press("Keep both");

        user.awaitRows("Contracts", "notes (2).md", "notes.md");
        assertThat(vault.names(vault.root())).doesNotContain("other.txt");
    }

    @Test
    public void theFocusDoesNotGoOnToLock() throws InterruptedException {
        user.choose("Vault", "Compact now"); // which disables the button that had the focus

        user.awaitLabel("done: compact the vault");
        assertThat(user.isInTree()).isTrue();
    }

    @Test
    public void whatIsAskedOverTheWindowGoesWithTheScreen() throws IOException, InterruptedException {
        user.selectRow("notes.md");
        user.pressForDialog("Delete");

        window.takeTheScreenOut();

        assertThat(user.hasDialog()).isFalse();
        assertThat(user.canPress("New folder")).isTrue();
        assertThat(vault.names(vault.root())).containsExactly("Contracts", "notes.md");
    }

    @Test
    public void aNameIsNotAskedForOnceTheVaultIsLocked() throws InterruptedException {
        user.pressForDialog("New folder");

        window.takeTheScreenOut();

        assertThat(user.hasDialog()).isFalse();
    }

    @Test
    public void nothingStartsOnceTheVaultIsLocked() throws IOException, InterruptedException {
        final Path file = vault.disk().file("new.txt", "text");
        window.takeTheScreenOut();
        vault.vault().close();

        window.importInto(vault.root(), file);
        assertThat(user.canPress("New folder")).isTrue();

        window.exportTo(vault.disk().path(), vault.entry("notes.md"));
        assertThat(user.canPress("New folder")).isTrue();
    }

    @Test
    public void aFailureIsNotToldOnceTheVaultIsLocked() throws IOException, InterruptedException {
        window.importInto(vault.folder("Contracts"), vault.disk().file("notes.md", "text"));
        user.awaitLabel("done: import notes.md");
        user.awaitCanPress("New folder");
        final Entry notes = vault.entry("notes.md");
        final VaultFolder whereItIsTaken = vault.folder("Contracts");
        final List<Throwable> thrown = new CopyOnWriteArrayList<>();

        FxTestToolkit.run(() -> {
            Thread.currentThread().setUncaughtExceptionHandler((fxThread, failure) -> thrown.add(failure));
            window.screen().actions().move(notes, whereItIsTaken);
            window.frame().setCenter(null); // before the failure is there
        });

        user.awaitCanPress("New folder");
        FxTestToolkit.run(() -> Thread.currentThread().setUncaughtExceptionHandler(null));
        assertThat(user.hasDialog()).isFalse();
        assertThat(thrown).isEmpty();
    }

    private void startALongImport() throws IOException, InterruptedException {
        window.importInto(vault.root(), vault.endlessFile("film.mov"));
        user.awaitLabel("running: import film.mov");
        user.awaitProgress();
    }

    private boolean isBusy() throws InterruptedException {
        return FxTestToolkit.call(window.screen()::isBusy);
    }

    private CompletableFuture<Boolean> askToLeave() {
        final CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Platform.runLater(() -> answer.complete(window.screen().askToLeave())); // waits for the user's answer
        return answer;
    }
}
