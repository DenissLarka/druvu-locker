package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import javafx.scene.input.KeyCode;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for changing what is in the vault, through the buttons and the dialogs. */
public class VaultActionsTest {

    private static final String NAME = "Name";
    private static final String NEW_FOLDER = "New folder";
    private static final String RENAME = "Rename";
    private static final String DELETE = "Delete";

    private TestVault vault;
    private VaultWindow window;
    private ScreenDriver user;

    @BeforeMethod
    public void openAVault() throws IOException, InterruptedException {
        vault = TestVault.with("Contracts/2026/lease.pdf", "Contracts/notes.md", "notes.md", "report.tar.gz");
        window = VaultWindow.of(vault);
        user = window.user();
    }

    @AfterMethod(alwaysRun = true)
    public void closeIt() throws IOException, InterruptedException {
        window.close();
        vault.close();
    }

    @Test
    public void aNewFolderGoesToTheTopWhenNothingIsSelected() throws InterruptedException {
        final ScreenDriver dialog = user.pressForDialog(NEW_FOLDER);
        assertThat(dialog.canPress("Create")).isFalse();
        dialog.type(NAME, "Photos");
        dialog.press("Create");

        user.awaitRows("Contracts", "notes.md", "Photos", "report.tar.gz");
        assertThat(user.selectedRow()).isEqualTo("Photos");
        assertThat(user.hasDialog()).isFalse();
    }

    @Test
    public void spacesAroundATypedNameAreNoPartOfIt() throws IOException, InterruptedException {
        addFolder("  Summer photos ");
        user.awaitSelectedRow("Summer photos");

        final ScreenDriver dialog = user.pressForDialog(RENAME);
        dialog.type(NAME, " Winter photos  ");
        dialog.press(RENAME);

        user.awaitSelectedRow("Winter photos");
        assertThat(vault.names(vault.root())).contains("Winter photos").doesNotContain("Summer photos");
    }

    @Test
    public void aClickUnderTheRowsIsTheWayBackToTheTop() throws InterruptedException {
        user.selectRow("lease.pdf");

        user.clickUnderTheRows();
        addFolder("Photos");

        user.awaitSelectedRow("Photos");
        assertThat(user.rows()).contains("Photos");
    }

    @Test
    public void aNewFolderGoesBesideTheSelectedFileAndIntoTheSelectedFolder() throws IOException, InterruptedException {
        user.selectRow("lease.pdf");
        addFolder("Old");
        user.awaitSelectedRow("Old");

        addFolder("Older");
        user.awaitSelectedRow("Older");

        assertThat(vault.names(vault.folder("Contracts/2026"))).containsExactly("lease.pdf", "Old");
        assertThat(vault.names(vault.folder("Contracts/2026/Old"))).containsExactly("Older");
    }

    @Test
    public void theEndingOfAFileIsNotSelectedForARename() throws InterruptedException {
        user.selectRow("report.tar.gz");
        assertThat(user.pressForDialog(RENAME).selected(NAME)).isEqualTo("report.tar");
    }

    @Test
    public void aFolderIsRenamedAsAWhole() throws InterruptedException {
        user.selectRow("2026");
        final ScreenDriver dialog = user.pressForDialog(RENAME);
        assertThat(dialog.selected(NAME)).isEqualTo("2026");

        dialog.type(NAME, "This year");
        dialog.press(RENAME);

        user.awaitSelectedRow("This year");
        assertThat(user.rows()).containsExactly("Contracts", "  notes.md", "  This year", "notes.md", "report.tar.gz");
    }

    @Test
    public void aNameThatCannotBeIsToldInTheDialog() throws InterruptedException {
        user.selectRow("report.tar.gz");
        final ScreenDriver dialog = user.pressForDialog(RENAME);

        dialog.type(NAME, "NOTES.md");
        dialog.press(RENAME);
        dialog.awaitLabel("The name is taken in this folder: NOTES.md");

        dialog.type(NAME, "notes/old.md");
        dialog.press(RENAME);
        dialog.awaitLabel("A name cannot contain / \\ : * ? \" < > | or invisible characters: notes/old.md");

        dialog.type(NAME, "old notes.md");
        dialog.press(RENAME);
        user.awaitSelectedRow("old notes.md");
        assertThat(user.hasDialog()).isFalse();
    }

    @Test
    public void nothingIsDeletedWithoutAYes() throws InterruptedException {
        user.selectRow("report.tar.gz");

        final ScreenDriver question = user.pressForDialog(DELETE);
        assertThat(question.labels()).contains("Delete report.tar.gz?", "This cannot be undone.");
        assertThat(question.defaultButton()).isEqualTo("Cancel");
        question.press("Cancel");
        assertThat(user.hasDialog()).isFalse();

        user.pressForDialog(DELETE).askToClose();
        assertThat(user.hasDialog()).isFalse();
        assertThat(user.rows()).containsExactly("Contracts", "notes.md", "report.tar.gz");
    }

    @Test
    public void theDeleteKeyAsksToo() throws InterruptedException {
        user.selectRow("report.tar.gz");

        user.pressKeyInTree(KeyCode.DELETE);
        user.awaitDialog().press(DELETE);

        user.awaitRows("Contracts", "notes.md");
        assertThat(user.selectedRow()).isEmpty();
    }

    @Test
    public void aFolderIsDeletedWithAWordAboutWhatIsInIt() throws InterruptedException {
        user.selectRow("Contracts");

        final ScreenDriver question = user.pressForDialog(DELETE);
        assertThat(question.labels()).contains("2 files in it will be deleted too. This cannot be undone.");
        question.press(DELETE);

        user.awaitRows("notes.md", "report.tar.gz");
    }

    @Test
    public void aTakenNameInTheOtherFolderIsTold() throws IOException, InterruptedException {
        window.move(vault.entry("notes.md"), vault.folder("Contracts"));

        final ScreenDriver told = user.awaitDialog();
        assertThat(told.labels()).contains("Could not move notes.md", "The name is taken in this folder: notes.md");
        told.press("OK");

        assertThat(user.hasDialog()).isFalse();
        assertThat(user.rows()).containsExactly("Contracts", "notes.md", "report.tar.gz");
    }

    @Test
    public void theVaultIsMadeCompact() throws IOException, InterruptedException {
        vault.vault().delete(vault.entry("report.tar.gz"));
        final long dead = vault.vault().space().dead();

        user.choose("Vault", "Compact now");

        user.awaitToast("The vault is compact now. " + Wording.size(dead) + " were freed.");
        assertThat(vault.vault().space().dead()).isLessThan(dead);
    }

    /** Making the vault compact moves the content of every file, which makes none of them new. */
    @Test
    public void afterItWasMadeCompactOnlyWhatIsNewIsSelected() throws IOException, InterruptedException {
        final long dead = vault.vault().space().dead();
        user.choose("Vault", "Compact now");
        user.awaitToast("The vault is compact now. " + Wording.size(dead) + " were freed.");

        addFolder("Photos");

        user.awaitSelectedRow("Photos");
    }

    @Test
    public void lockIsForTheWindow() throws InterruptedException {
        user.press("Lock");

        assertThat(window.lockPressed()).hasValue(1);
    }

    private void addFolder(String name) throws InterruptedException {
        final ScreenDriver dialog = user.pressForDialog(NEW_FOLDER);
        dialog.type(NAME, name);
        dialog.press("Create");
    }
}
