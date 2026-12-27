package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.stream.IntStream;
import javafx.scene.input.KeyCode;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for what the tree shows, and for what stays open and selected when the vault or the search changes. */
public class VaultTreeTest {

    private static final String SEARCH = "Search by name";

    private TestVault vault;
    private VaultWindow window;
    private ScreenDriver user;

    @BeforeMethod
    public void openAVault() throws IOException, InterruptedException {
        vault = TestVault.with("Contracts/2026/lease.pdf", "Contracts/policy.pdf", "Taxes/return.pdf", "notes.md");
        window = VaultWindow.of(vault);
        user = window.user();
    }

    @AfterMethod(alwaysRun = true)
    public void closeIt() throws IOException, InterruptedException {
        window.close();
        vault.close();
    }

    @Test
    public void theTopLevelIsShownAndNothingIsSelected() throws InterruptedException {
        assertThat(user.rows()).containsExactly("Contracts", "notes.md", "Taxes");
        assertThat(user.selectedRow()).isEmpty();
        assertThat(user.labels()).contains("4 files, 68 bytes");
        assertThat(user.buttons()).doesNotContain("Rename");
    }

    @Test
    public void aChangeKeepsWhatIsOpenAndWhatIsSelected() throws IOException, InterruptedException {
        user.openRow("Taxes");
        user.openRow("Contracts");
        user.selectRow("policy.pdf");

        window.move(vault.entry("notes.md"), vault.folder("Contracts/2026"));

        user.awaitRows("Contracts", "  2026", "  policy.pdf", "Taxes", "  return.pdf");
        assertThat(user.selectedRow()).isEqualTo("policy.pdf");
    }

    @Test
    public void whatIsMovedStaysSelectedInItsNewFolder() throws IOException, InterruptedException {
        user.selectRow("notes.md");

        window.move(vault.entry("notes.md"), vault.folder("Taxes"));

        user.awaitRows("Contracts", "Taxes", "  notes.md", "  return.pdf");
        assertThat(user.selectedRow()).isEqualTo("notes.md");
    }

    @Test
    public void aNewEntryIsSelectedAndScrolledTo() throws IOException, InterruptedException {
        for (int number : IntStream.range(0, 60).toArray()) {
            vault.disk().file("many/file " + number, "text");
        }
        window.importInto(vault.root(), vault.disk().path().resolve("many"));
        user.awaitSelectedRow("many");
        user.openRow("many");
        assertThat(user.canSeeRow("Taxes")).isFalse();

        window.importInto(vault.root(), vault.disk().file("the last one", "text"));

        user.awaitSelectedRow("the last one");
        assertThat(user.canSeeRow("the last one")).isTrue();
    }

    @Test
    public void aReplacedFileIsSelected() throws IOException, InterruptedException {
        user.selectRow("Taxes");
        window.importInto(vault.root(), vault.disk().file("notes.md", "a newer text"));

        user.awaitDialog().press("Replace");

        user.awaitSelectedRow("notes.md");
    }

    @Test
    public void aSearchShowsWhatItFindsAndItsEndBringsTheTreeBack() throws InterruptedException {
        user.openRow("Taxes");
        user.selectRow("notes.md");

        user.type(SEARCH, "LEASE");
        user.awaitRows("Contracts", "  2026", "    lease.pdf");
        assertThat(user.selectedRow()).isEmpty();

        user.goTo(SEARCH);
        user.pressKey(KeyCode.ESCAPE);
        user.awaitRows("Contracts", "notes.md", "Taxes", "  return.pdf");
        assertThat(user.selectedRow()).isEqualTo("notes.md");
    }

    @Test
    public void whatIsSelectedInASearchCanBeSeenAfterIt() throws InterruptedException {
        user.type(SEARCH, "lease");
        user.awaitRows("Contracts", "  2026", "    lease.pdf");
        user.selectRow("lease.pdf");

        user.type(SEARCH, "");

        user.awaitRows("Contracts", "  2026", "    lease.pdf", "  policy.pdf", "notes.md", "Taxes");
        assertThat(user.selectedRow()).isEqualTo("lease.pdf");
    }

    @Test
    public void aChangeDuringASearchIsShownInIt() throws IOException, InterruptedException {
        user.type(SEARCH, ".pdf");
        user.awaitRows("Contracts", "  2026", "    lease.pdf", "  policy.pdf", "Taxes", "  return.pdf");

        window.importInto(vault.folder("Taxes"), vault.disk().file("receipt.pdf", "text"));

        user.awaitSelectedRow("receipt.pdf");
        assertThat(user.rows())
                .containsExactly(
                        "Contracts",
                        "  2026",
                        "    lease.pdf",
                        "  policy.pdf",
                        "Taxes",
                        "  receipt.pdf",
                        "  return.pdf");
    }

    @Test
    public void aSearchEndsWhenItWouldHideWhatIsNew() throws IOException, InterruptedException {
        user.type(SEARCH, "lease");
        user.awaitRows("Contracts", "  2026", "    lease.pdf");

        window.importInto(vault.root(), vault.disk().file("photo.jpg", "text"));

        user.awaitSelectedRow("photo.jpg");
        assertThat(user.rows()).containsExactly("Contracts", "notes.md", "photo.jpg", "Taxes");
    }

    @Test
    public void theRightSideTellsAboutTheSelectedEntry() throws IOException, InterruptedException {
        user.openRow("Contracts");

        user.selectRow("2026");
        assertThat(user.labels()).containsSubsequence("Folder", "Contracts", "Inside", "1 file", "Size", "24 bytes");
        assertThat(user.labels()).doesNotContain("Changed", "Added");

        user.selectRow("lease.pdf");
        assertThat(user.labels())
                .containsSubsequence("Folder", "Contracts/2026", "Size", "24 bytes", "Changed", "Added");

        user.selectRow("notes.md");
        assertThat(user.labels()).containsSubsequence("Folder", "Top level", "Size", "8 bytes");
        assertThat(user.buttons()).contains("Export...", "Rename", "Delete");
    }
}
