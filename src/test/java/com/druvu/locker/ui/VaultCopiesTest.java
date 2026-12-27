package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.VaultFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the way in and out as the user sees it: what is asked about taken names, and what is told. */
public class VaultCopiesTest {

    private static final String KEEP_BOTH = "Keep both";
    private static final String REPLACE = "Replace";

    private TestVault vault;
    private VaultWindow window;
    private ScreenDriver user;

    @BeforeMethod
    public void openAVault() throws IOException, InterruptedException {
        vault = TestVault.with("Contracts/lease.pdf", "Contracts/policy.pdf", "notes.md");
        window = VaultWindow.of(vault);
        user = window.user();
    }

    @AfterMethod(alwaysRun = true)
    public void closeIt() throws IOException, InterruptedException {
        window.close();
        vault.close();
    }

    @Test
    public void namesThatTheImportChangedAreTold() throws IOException, InterruptedException {
        window.importInto(vault.root(), vault.disk().file("what?.txt", "text"));

        user.awaitToast("So that every system can write them, 1 name was changed, as in what_.txt.");
        assertThat(user.rows()).contains("what_.txt");
    }

    @Test
    public void nobodyIsAskedWhenNoNameIsTaken() throws IOException, InterruptedException {
        final Path photos = vault.disk().file("Photos/one.jpg", "1").getParent();

        window.importInto(vault.root(), photos);

        user.awaitLabel("done: import Photos");
        user.awaitRows("Contracts", "notes.md", "Photos");
        assertThat(user.labels()).contains("4 files, 48 bytes");
    }

    @Test
    public void takenNamesAreShownAndBothFilesCanBeKept() throws IOException, InterruptedException {
        importFiveOfWhichTwoAreTaken();

        final ScreenDriver question = user.awaitDialog();
        assertThat(question.labels())
                .contains(
                        "2 of the 5 files are there already",
                        "lease.pdf",
                        "policy.pdf",
                        "Keep both adds the new one as lease (2).pdf.\nReplace drops the old content for good.");
        assertThat(question.buttons()).containsExactlyInAnyOrder("Cancel", REPLACE, KEEP_BOTH);
        assertThat(question.defaultButton()).isEqualTo(KEEP_BOTH);
        question.press(KEEP_BOTH);

        user.awaitLabel("done: import 5 files");
        assertThat(vault.names(vault.folder("Contracts")))
                .containsExactly(
                        "a.txt", "b.txt", "c.txt", "lease (2).pdf", "lease.pdf", "policy (2).pdf", "policy.pdf");
    }

    @Test
    public void takenNamesCanBeReplaced() throws IOException, InterruptedException {
        importFiveOfWhichTwoAreTaken();

        user.awaitDialog().press(REPLACE);

        user.awaitLabel("done: import 5 files");
        assertThat(vault.names(vault.folder("Contracts")))
                .containsExactly("a.txt", "b.txt", "c.txt", "lease.pdf", "policy.pdf");
        assertThat(((VaultFile) vault.entry("Contracts/lease.pdf")).size()).isEqualTo("newer".length());
    }

    @Test
    public void nothingIsImportedWhenTheUserGivesUp() throws IOException, InterruptedException {
        importFiveOfWhichTwoAreTaken();

        user.awaitDialog().press("Cancel");

        assertThat(user.canPress("New folder")).isTrue();
        assertThat(vault.names(vault.folder("Contracts"))).containsExactly("lease.pdf", "policy.pdf");
    }

    @Test
    public void onlyFiveTakenNamesAreShown() throws IOException, InterruptedException {
        final String[] files = {"1.txt", "2.txt", "3.txt", "4.txt", "5.txt", "6.txt", "7.txt"};
        for (String file : files) {
            vault.disk().file("many/" + file, "text");
        }
        final Path many = vault.disk().path().resolve("many");
        window.importInto(vault.root(), many);
        user.awaitSelectedRow("many");

        window.importInto(vault.root(), many);

        assertThat(user.awaitDialog().labels())
                .contains("7 of the 7 files are there already", "many/1.txt", "many/5.txt", "and 2 more")
                .doesNotContain("many/6.txt");
    }

    @Test
    public void anImportOfNothingIsTold() throws IOException, InterruptedException {
        final Path link = Files.createSymbolicLink(
                vault.disk().path().resolve("link"), vault.disk().file("real.txt", "text"));

        window.importInto(vault.root(), link);

        user.awaitToast("There is nothing to import. Links and the vault itself are left out.");
        assertThat(user.rows()).containsExactly("Contracts", "notes.md");
    }

    @Test
    public void aFailureIsToldWithItsReason() throws InterruptedException {
        final Path missing = vault.disk().path().resolve("missing.txt");

        window.importInto(vault.root(), missing);

        final ScreenDriver told = user.awaitDialog();
        assertThat(told.labels())
                .contains("Could not prepare the import", "There is no file " + HomePath.shown(missing));
        told.press("OK");
        assertThat(user.canPress("New folder")).isTrue();
    }

    @Test
    public void anExportTellsWhereItIs() throws IOException, InterruptedException {
        final Path out = vault.disk().folder("out");

        window.exportTo(out, vault.entry("Contracts"));

        user.awaitToast("Exported to " + HomePath.shown(out.resolve("Contracts")));
        assertThat(out.resolve("Contracts/lease.pdf")).hasContent("Contracts/lease.pdf");
    }

    @Test
    public void anExportedFileCanReplaceAFile() throws IOException, InterruptedException {
        final Path taken = vault.disk().file("out/notes.md", "older");
        final Entry notes = vault.entry("notes.md");

        window.exportTo(taken.getParent(), notes);
        user.awaitDialog().press(KEEP_BOTH);
        user.awaitToast("Exported to " + HomePath.shown(taken.resolveSibling("notes (2).md")));
        assertThat(taken).hasContent("older");

        window.exportTo(taken.getParent(), notes);
        final ScreenDriver question = user.awaitDialog();
        assertThat(question.labels()).contains("notes.md is there already");
        question.press(REPLACE);
        user.awaitToast("Exported to " + HomePath.shown(taken));
        assertThat(taken).hasContent("notes.md");
    }

    @Test
    public void aFolderIsNeverReplaced() throws IOException, InterruptedException {
        final Path out = vault.disk().folder("out");
        vault.disk().file("out/Contracts/mine.txt", "text");
        vault.disk().file("out/notes.md/mine.txt", "text");

        window.exportTo(out, vault.entry("notes.md"));
        final ScreenDriver aboutAFile = user.awaitDialog();
        assertThat(aboutAFile.buttons()).containsExactlyInAnyOrder("Cancel", KEEP_BOTH);
        aboutAFile.press("Cancel");

        window.exportTo(out, vault.entry("Contracts"));
        final ScreenDriver aboutAFolder = user.awaitDialog();
        assertThat(aboutAFolder.buttons()).containsExactlyInAnyOrder("Cancel", KEEP_BOTH);
        aboutAFolder.press(KEEP_BOTH);

        user.awaitToast("Exported to " + HomePath.shown(out.resolve("Contracts (2)")));
        assertThat(out.resolve("Contracts/mine.txt")).exists();
    }

    private void importFiveOfWhichTwoAreTaken() throws IOException, InterruptedException {
        window.importInto(
                vault.folder("Contracts"),
                vault.disk().file("new/policy.pdf", "newer"),
                vault.disk().file("new/a.txt", "a"),
                vault.disk().file("new/lease.pdf", "newer"),
                vault.disk().file("new/b.txt", "b"),
                vault.disk().file("new/c.txt", "c"));
    }
}
