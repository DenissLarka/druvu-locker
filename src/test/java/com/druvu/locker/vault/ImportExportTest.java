package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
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
        final Path exported = vault.exportTo(only().id(), out);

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
        vault.addFolder(Vault.ROOT, "secret plans");

        final String raw = new String(Files.readAllBytes(location), StandardCharsets.ISO_8859_1);

        assertThat(raw).startsWith("LOCKER").doesNotContain("salary", "private", "secret", "plans");
    }

    @Test
    public void manyFilesAreOneSave() throws IOException {
        for (int i = 0; i < 20; i++) {
            disk.file("many/" + i + ".txt", "text " + i);
        }
        vault.addFolder(Vault.ROOT, "a second save, so that both headers are written");
        final long before = newestSaveNumber();

        importIt(disk.path().resolve("many"));

        assertThat(newestSaveNumber()).isEqualTo(before + 1);
        final Entry many = vault.inside(Vault.ROOT).getLast();
        assertThat(vault.inside(many.id())).hasSize(20);
    }

    @Test
    public void aTakenNameIsReplacedOrNumbered() throws IOException {
        importIt(disk.file("one/note.txt", "first"));
        final UUID first = only().id();

        vault.importFrom(List.of(disk.file("two/note.txt", "second")), Vault.ROOT, TakenName.KEEP_BOTH);
        vault.importFrom(List.of(disk.file("three/NOTE.txt", "third")), Vault.ROOT, TakenName.REPLACE);

        assertThat(vault.inside(Vault.ROOT)).extracting(Entry::name).containsExactly("note (2).txt", "note.txt");
        assertThat(vault.exportTo(first, out)).hasFileName("note.txt").hasContent("third");
    }

    @Test
    public void aFolderThatIsThereAlreadyIsFilledUp() throws IOException {
        importIt(disk.file("a/papers/one.txt", "1").getParent());
        importIt(disk.file("b/papers/two.txt", "2").getParent());

        assertThat(vault.inside(only().id())).extracting(Entry::name).containsExactly("one.txt", "two.txt");
    }

    @Test
    public void linksAndTheVaultItselfStayOut() throws IOException {
        final Path note = disk.file("note.txt", "text");
        Files.createSymbolicLink(disk.path().resolve("link.txt"), note);

        importIt(disk.path());

        assertThat(vault.inside(only().id())).extracting(Entry::name).containsExactly("note.txt", "out");
    }

    @Test
    public void anImportThatFailsBringsInNothing() throws IOException {
        final Path there = disk.file("there.txt", "text");
        final Path missing = disk.path().resolve("gone.txt");

        assertThatThrownBy(() -> vault.importFrom(List.of(there, missing), Vault.ROOT, TakenName.KEEP_BOTH))
                .isInstanceOf(NoSuchFileException.class);

        assertThat(vault.inside(Vault.ROOT)).isEmpty();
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

        assertThatThrownBy(() -> vault.exportTo(only().id(), out)).isInstanceOf(FileAlreadyExistsException.class);

        assertThat(TestFolder.tree(out)).containsExactly("note.txt");
        assertThat(out.resolve("note.txt")).hasContent("already here");
    }

    @Test
    public void anExportOfADamagedFileLeavesNothingBehind() throws IOException {
        disk.file("papers/a good one.txt", "good");
        importIt(disk.file("papers/big.bin", "x".repeat(SealedFile.CHUNK_SIZE + 10))
                .getParent());
        final VaultFile big = (VaultFile) vault.inside(only().id()).get(1);
        try (RandomAccessFile raw = new RandomAccessFile(location.toFile(), "rw")) {
            raw.seek(big.content().position() + SealedFile.CHUNK_SIZE + SealingKey.OVERHEAD + 20);
            raw.write(0);
            raw.write(0);
        }

        assertThatThrownBy(() -> vault.exportTo(only().id(), out)).isInstanceOf(DamagedVaultException.class);

        assertThat(TestFolder.tree(out)).isEmpty();
    }

    private void importIt(Path source) throws IOException {
        vault.importFrom(List.of(source), Vault.ROOT, TakenName.KEEP_BOTH);
    }

    private Entry only() throws IOException {
        final List<Entry> entries = vault.inside(Vault.ROOT);
        assertThat(entries).hasSize(1);
        return entries.getFirst();
    }

    private long newestSaveNumber() throws IOException {
        final byte[] start = Files.readAllBytes(location);
        long newest = 0;
        for (int header = 0; header < 2; header++) {
            final byte[] bytes = Arrays.copyOfRange(start, header * Header.SIZE, (header + 1) * Header.SIZE);
            newest = Math.max(newest, Header.read(bytes).saveNumber());
        }
        return newest;
    }
}
