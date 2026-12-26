package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.locker.TestFolder;
import com.druvu.locker.sealedfile.DamagedVaultException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the way in and out: files come out as they went in, and never half or over another file. */
public class ImportExportTest {

    private static final char[] PASSWORD = "correct horse battery".toCharArray();

    private TestFolder disk;
    private Path location;
    private Path out;
    private Vault vault;

    @BeforeMethod
    public void create() throws IOException {
        disk = TestFolder.create();
        location = disk.path().resolve("vault.locker");
        out = disk.folder("out");
        vault = Vault.create(location, PASSWORD);
    }

    @AfterMethod(alwaysRun = true)
    public void cleanUp() throws IOException {
        vault.close();
        disk.close();
    }

    @Test
    public void aFolderComesOutAsItWentIn() throws IOException {
        final Path letter = disk.file("papers/letters/hello.txt", "hello");
        disk.file("papers/empty.txt", "");
        disk.folder("papers/nothing in here");
        Files.setLastModifiedTime(letter, FileTime.from(Instant.parse("2020-02-29T12:00:00Z")));

        importIt(disk.path().resolve("papers"));
        vault.close();
        vault = Vault.open(location, PASSWORD);
        final Path exported = vault.export(only(), out);

        assertThat(exported).isEqualTo(out.resolve("papers"));
        assertThat(TestFolder.tree(out))
                .containsExactly(
                        "papers",
                        "papers/empty.txt",
                        "papers/letters",
                        "papers/letters/hello.txt",
                        "papers/nothing in here");
        assertThat(exported.resolve("letters/hello.txt")).hasContent("hello");
        assertThat(Files.getLastModifiedTime(exported.resolve("letters/hello.txt")))
                .isEqualTo(Files.getLastModifiedTime(letter));
    }

    @Test
    public void theVaultFileShowsNoNameAndNoContent() throws IOException {
        importIt(disk.file("salary-2026.txt", "a very private number"));
        vault.addFolder(vault.root(), "secret plans");

        final String raw = new String(Files.readAllBytes(location), StandardCharsets.ISO_8859_1);

        assertThat(raw).startsWith("LOCKER").doesNotContain("salary", "private", "secret", "plans");
    }

    @Test
    public void manyFilesAreOneSave() throws IOException {
        for (int i = 0; i < 20; i++) {
            disk.file("many/" + i + ".txt", "text " + i);
        }
        vault.addFolder(vault.root(), "a second save, so that both headers are written");
        final long before = newestSaveNumber();

        importIt(disk.path().resolve("many"));

        assertThat(newestSaveNumber()).isEqualTo(before + 1);
        final Entry many = vault.inside(vault.root()).getLast();
        assertThat(vault.inside((VaultFolder) many)).hasSize(20);
    }

    @Test
    public void aTakenNameIsReplacedOrNumbered() throws IOException {
        importIt(disk.file("one/note.txt", "first"));
        final Entry first = only();

        vault.importInto(vault.root(), List.of(disk.file("two/note.txt", "second")), TakenName.KEEP_BOTH);
        vault.importInto(vault.root(), List.of(disk.file("three/NOTE.txt", "third")), TakenName.REPLACE);

        assertThat(vault.inside(vault.root())).extracting(Entry::name).containsExactly("note (2).txt", "note.txt");
        assertThat(vault.export(first, out)).hasFileName("note.txt").hasContent("third");
    }

    @Test
    public void aFolderThatIsThereAlreadyIsFilledUp() throws IOException {
        importIt(disk.file("a/papers/one.txt", "1").getParent());
        importIt(disk.file("b/papers/two.txt", "2").getParent());

        assertThat(vault.inside((VaultFolder) only())).extracting(Entry::name).containsExactly("one.txt", "two.txt");
    }

    @Test
    public void linksAndTheVaultItselfStayOut() throws IOException {
        final Path note = disk.file("note.txt", "text");
        Files.createSymbolicLink(disk.path().resolve("link.txt"), note);

        importIt(disk.path());

        assertThat(vault.inside((VaultFolder) only())).extracting(Entry::name).containsExactly("note.txt", "out");
    }

    @Test
    public void anImportThatFailsBringsInNothing() throws IOException {
        final Path there = disk.file("there.txt", "text");
        final Path missing = disk.path().resolve("gone.txt");

        assertThatThrownBy(() -> vault.importInto(vault.root(), List.of(there, missing), TakenName.KEEP_BOTH))
                .isInstanceOf(NoSuchFileException.class);

        assertThat(vault.inside(vault.root())).isEmpty();
    }

    @Test
    public void aWholeDiskIsRefused() {
        final Path root = location.toAbsolutePath().getRoot();

        assertThatThrownBy(() -> importIt(root)).isInstanceOf(IOException.class).hasMessageContaining("whole disk");
    }

    @Test
    public void anExportNeverWritesOverAFile() throws IOException {
        importIt(disk.file("note.txt", "from the vault"));
        disk.file("out/note.txt", "already here");

        assertThatThrownBy(() -> vault.export(only(), out)).isInstanceOf(FileAlreadyExistsException.class);

        assertThat(TestFolder.tree(out)).containsExactly("note.txt");
        assertThat(out.resolve("note.txt")).hasContent("already here");
    }

    @Test
    public void anExportOfADamagedFileLeavesNothingBehind() throws IOException {
        disk.file("papers/a good one.txt", "good");
        importIt(disk.file("papers/big.bin", "x".repeat((1 << 20) + 10)).getParent());
        try (RandomAccessFile raw = new RandomAccessFile(location.toFile(), "rw")) {
            raw.seek(raw.length() / 2); // in the big file, which is nearly all of the vault
            raw.write(new byte[16]);
        }

        assertThatThrownBy(() -> vault.export(only(), out)).isInstanceOf(DamagedVaultException.class);

        assertThat(TestFolder.tree(out)).isEmpty();
    }

    private void importIt(Path source) throws IOException {
        vault.importInto(vault.root(), List.of(source), TakenName.KEEP_BOTH);
    }

    private Entry only() throws IOException {
        final List<Entry> entries = vault.inside(vault.root());
        assertThat(entries).hasSize(1);
        return entries.getFirst();
    }

    /** The save number is readable in both headers, at a place that the format fixes. */
    private long newestSaveNumber() throws IOException {
        final ByteBuffer bytes = ByteBuffer.wrap(Files.readAllBytes(location));
        return Math.max(bytes.getLong(109), bytes.getLong(4096 + 109));
    }
}
