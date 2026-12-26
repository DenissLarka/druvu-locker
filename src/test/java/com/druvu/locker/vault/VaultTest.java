package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the vault on the disk: every change is there after a reopen, a refused one leaves no trace. */
public class VaultTest {

    private static final String PASSWORD = "correct horse battery";

    private TestFolder disk;
    private Path location;
    private Vault vault;

    @BeforeMethod
    public void create() throws IOException {
        disk = TestFolder.create();
        location = disk.path().resolve("vault.locker");
        vault = Vault.create(location, PASSWORD.toCharArray());
    }

    @AfterMethod(alwaysRun = true)
    public void cleanUp() throws IOException {
        vault.close();
        disk.close();
    }

    @Test
    public void foldersAreThereAfterAReopen() throws IOException {
        final VaultFolder papers = vault.addFolder(Vault.ROOT, "papers");
        vault.addFolder(papers.id(), "taxes");

        reopen();

        assertThat(names(Vault.ROOT)).containsExactly("papers");
        assertThat(names(papers.id())).containsExactly("taxes");
    }

    @Test
    public void aFolderIsRenamedMovedAndDeletedWithWhatIsInIt() throws IOException {
        final VaultFolder papers = vault.addFolder(Vault.ROOT, "papers");
        final VaultFolder taxes = vault.addFolder(papers.id(), "taxes");
        vault.addFolder(taxes.id(), "2026");

        vault.rename(taxes.id(), "tax returns");
        vault.move(taxes.id(), Vault.ROOT);
        reopen();

        assertThat(names(Vault.ROOT)).containsExactly("papers", "tax returns");
        assertThat(names(papers.id())).isEmpty();
        assertThat(names(taxes.id())).containsExactly("2026");

        vault.delete(taxes.id());
        reopen();

        assertThat(names(Vault.ROOT)).containsExactly("papers");
    }

    @Test
    public void aRefusedChangeLeavesNoTrace() throws IOException {
        final VaultFolder papers = vault.addFolder(Vault.ROOT, "papers");
        final VaultFolder photos = vault.addFolder(Vault.ROOT, "photos");
        final long size = Files.size(location);

        assertThatThrownBy(() -> vault.rename(photos.id(), "Papers")).isInstanceOf(FileAlreadyExistsException.class);
        assertThatThrownBy(() -> vault.rename(photos.id(), "../out")).isInstanceOf(InvalidPathException.class);
        assertThatThrownBy(() -> vault.move(papers.id(), papers.id())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> vault.delete(UUID.randomUUID())).hasMessageContaining("not in the vault");

        assertThat(names(Vault.ROOT)).containsExactly("papers", "photos");
        assertThat(Files.size(location)).isEqualTo(size);
    }

    @Test
    public void anExistingFileIsNeverTurnedIntoAVault() throws IOException {
        final Path letter = disk.file("letter.txt", "dear all");

        assertThatThrownBy(() -> Vault.create(letter, PASSWORD.toCharArray()))
                .isInstanceOf(FileAlreadyExistsException.class);

        assertThat(letter).hasContent("dear all");
    }

    @Test
    public void anOpenVaultCannotBeOpenedAgain() throws IOException {
        assertThatThrownBy(() -> Vault.open(location, PASSWORD.toCharArray()))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("already open");
    }

    @Test
    public void aWrongPasswordLeavesTheVaultFreeForTheNextTry() throws IOException {
        vault.close();

        assertThatThrownBy(() -> Vault.open(location, "wrong".toCharArray()))
                .isInstanceOf(WrongPasswordException.class);

        reopen();
        assertThat(names(Vault.ROOT)).isEmpty();
    }

    private void reopen() throws IOException {
        vault.close();
        vault = Vault.open(location, PASSWORD.toCharArray());
    }

    private List<String> names(UUID folder) throws IOException {
        return vault.inside(folder).stream().map(Entry::name).toList();
    }
}
