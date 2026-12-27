package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.locker.TestFolder;
import com.druvu.locker.sealedfile.WrongPasswordException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Set;
import org.testng.SkipException;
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
    public void closeIt() throws IOException {
        vault.close();
        disk.close();
    }

    @Test
    public void aNewVaultIsOneFileAndEmpty() throws IOException {
        assertThat(TestFolder.tree(disk.path())).containsExactly("vault.locker");
        assertThat(vault.inside(vault.root())).isEmpty();
        assertThat(vault.isOlderSave()).isFalse();
    }

    @Test
    public void foldersAreThereAfterAReopen() throws IOException {
        final VaultFolder papers = vault.addFolder(vault.root(), "papers");
        final VaultFolder taxes = vault.addFolder(papers, "taxes");

        reopen();

        assertThat(vault.inside(vault.root())).containsExactly(papers);
        assertThat(vault.inside(papers)).containsExactly(taxes);
    }

    @Test
    public void aFolderIsRenamedMovedAndDeletedWithWhatIsInIt() throws IOException {
        final VaultFolder papers = vault.addFolder(vault.root(), "papers");
        final VaultFolder taxes = vault.addFolder(papers, "taxes");
        final VaultFolder year = vault.addFolder(taxes, "2026");

        vault.rename(taxes, "tax returns");
        vault.move(taxes, vault.root());
        reopen();

        assertThat(names(vault.root())).containsExactly("papers", "tax returns");
        assertThat(vault.inside(papers)).isEmpty();
        assertThat(vault.inside(taxes)).containsExactly(year);

        vault.delete(taxes);
        reopen();

        assertThat(vault.inside(vault.root())).containsExactly(papers);
    }

    @Test
    public void anEntryFromBeforeAChangeStillWorks() throws IOException {
        final VaultFolder asItWas = vault.addFolder(vault.root(), "papers");
        vault.rename(asItWas, "letters");

        final VaultFolder archive = vault.addFolder(vault.root(), "archive");
        vault.move(asItWas, archive);

        assertThat(vault.inside(vault.root())).containsExactly(archive);
        assertThat(names(archive)).containsExactly("letters");
    }

    @Test
    public void aRefusedChangeLeavesNoTrace() throws IOException {
        final VaultFolder papers = vault.addFolder(vault.root(), "papers");
        final VaultFolder photos = vault.addFolder(vault.root(), "photos");
        final long size = Files.size(location);

        assertThatThrownBy(() -> vault.rename(photos, "Papers")).isInstanceOf(FileAlreadyExistsException.class);
        assertThatThrownBy(() -> vault.rename(photos, "../out")).isInstanceOf(InvalidPathException.class);
        assertThatThrownBy(() -> vault.move(papers, papers)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> vault.delete(VaultFolder.named("never added")))
                .isInstanceOf(NoSuchFileException.class);

        assertThat(vault.inside(vault.root())).containsExactly(papers, photos);
        assertThat(Files.size(location)).isEqualTo(size);
    }

    @Test
    public void anExistingFileIsNeverTurnedIntoAVault() throws IOException {
        final Path letter = disk.file("letter.txt", "dear all");

        assertThatThrownBy(() -> Vault.create(letter, PASSWORD.toCharArray()))
                .isInstanceOf(FileAlreadyExistsException.class);

        assertThat(letter).hasContent("dear all");
        assertThat(TestFolder.tree(disk.path())).containsExactly("letter.txt", "vault.locker");
    }

    @Test
    public void anOpenVaultCannotBeOpenedAgain() {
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
        assertThat(vault.inside(vault.root())).isEmpty();
    }

    @Test
    public void theChangedPasswordOpensTheVault() throws IOException {
        final VaultFolder papers = vault.addFolder(vault.root(), "papers");

        vault.changePassword(PASSWORD.toCharArray(), "another password".toCharArray());
        vault.close();

        assertThatThrownBy(this::reopen).isInstanceOf(WrongPasswordException.class);
        vault = Vault.open(location, "another password".toCharArray());
        assertThat(vault.inside(vault.root())).containsExactly(papers);
    }

    @Test
    public void aCleanUpFreesWhatWasDeletedAndKeepsTheRest() throws IOException {
        final VaultFolder papers = vault.addFolder(vault.root(), "papers");
        importInto(papers, disk.file("keep.txt", "to keep"));
        importInto(papers, disk.file("drop.txt", "x".repeat(500_000)));
        vault.delete(vault.inside(papers).getFirst());
        assertThat(vault.space().dead()).isGreaterThan(500_000);

        vault.cleanUp();

        assertThat(vault.space().dead()).isZero();
        assertThat(Files.size(location)).isEqualTo(vault.space().size()).isLessThan(10_000);
        reopen();
        assertThat(names(papers)).containsExactly("keep.txt");
        final ExportPlan plan = vault.planExport(vault.inside(papers).getFirst(), disk.folder("out"));
        assertThat(vault.export(plan, IfTaken.KEEP_BOTH, new RecordingMonitor()))
                .hasContent("to keep");
    }

    @Test
    public void aVaultThatCannotBeCleanedUpOpensAllTheSame() throws IOException {
        if (!Files.getFileStore(location).supportsFileAttributeView("posix")) {
            throw new SkipException("Windows has no read-only folders");
        }
        final VaultFolder papers = vault.addFolder(vault.root(), "papers");
        leaveMostlyDead();
        final Set<PosixFilePermission> before = Files.getPosixFilePermissions(disk.path());
        Files.setPosixFilePermissions(disk.path(), PosixFilePermissions.fromString("r-x------"));
        try {
            reopen();
        } finally {
            Files.setPosixFilePermissions(disk.path(), before);
        }

        assertThat(Files.size(location)).isGreaterThan(101L << 20);
        assertThat(vault.inside(vault.root())).containsExactly(papers);
        vault.rename(papers, "still at work");
    }

    private void leaveMostlyDead() throws IOException {
        final Path large = disk.path().resolve("large.bin");
        try (RandomAccessFile zeros = new RandomAccessFile(large.toFile(), "rw")) {
            zeros.setLength(101L << 20);
        }
        importInto(vault.root(), large);
        vault.delete(vault.inside(vault.root()).getFirst());
        assertThat(Files.size(location)).isGreaterThan(101L << 20);
    }

    @Test
    public void openingCleansUpAVaultThatIsMostlyDead() throws IOException {
        leaveMostlyDead();

        reopen();

        assertThat(Files.size(location)).isLessThan(10_000);
    }

    private void importInto(VaultFolder folder, Path source) throws IOException {
        vault.importAll(vault.planImport(folder, List.of(source)), IfTaken.KEEP_BOTH, new RecordingMonitor());
    }

    private void reopen() throws IOException {
        vault.close();
        vault = Vault.open(location, PASSWORD.toCharArray());
    }

    private List<String> names(VaultFolder folder) throws IOException {
        return vault.inside(folder).stream().map(Entry::name).toList();
    }
}
