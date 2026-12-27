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
import java.nio.file.FileSystemException;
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
    public void closeIt() throws IOException {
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
        final Path exported = export(only());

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

        importAll(IfTaken.KEEP_BOTH, disk.file("two/note.txt", "second"));
        importAll(IfTaken.REPLACE, disk.file("three/NOTE.txt", "third"));

        assertThat(vault.inside(vault.root())).extracting(Entry::name).containsExactly("note (2).txt", "note.txt");
        assertThat(export(first)).hasFileName("note.txt").hasContent("third");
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

        assertThatThrownBy(() -> importAll(IfTaken.KEEP_BOTH, there, missing)).isInstanceOf(NoSuchFileException.class);

        assertThat(vault.inside(vault.root())).isEmpty();
    }

    @Test
    public void anImportThatFailsHalfwayLeavesTheVaultAsLargeAsItWas() throws IOException {
        final Path there = disk.file("there.bin", "x".repeat(3_000_000));
        final Path gone = disk.file("gone.txt", "text");
        final ImportPlan plan = vault.planImport(vault.root(), List.of(there, gone));
        Files.delete(gone);
        final long before = Files.size(location);

        assertThatThrownBy(() -> vault.importAll(plan, IfTaken.KEEP_BOTH, new RecordingMonitor()))
                .isInstanceOf(NoSuchFileException.class);

        assertThat(location).hasSize(before);
        importIt(there);
        vault.close();
        vault = Vault.open(location, PASSWORD);
        assertThat(export(only())).hasSameBinaryContentAs(there);
    }

    @Test
    public void aWholeDiskIsRefused() {
        final Path root = location.toAbsolutePath().getRoot();

        assertThatThrownBy(() -> importIt(root)).isInstanceOf(IOException.class).hasMessageContaining("whole disk");
    }

    @Test
    public void anExportNeverWritesOverAFileUnasked() throws IOException {
        importIt(disk.file("note.txt", "from the vault"));
        disk.file("out/note.txt", "already here");

        assertThat(export(only())).hasFileName("note (2).txt").hasContent("from the vault");
        assertThat(out.resolve("note.txt")).hasContent("already here");

        assertThat(export(only(), IfTaken.REPLACE, new RecordingMonitor())).hasFileName("note.txt");
        assertThat(out.resolve("note.txt")).hasContent("from the vault");
        assertThat(TestFolder.tree(out)).containsExactly("note (2).txt", "note.txt");
    }

    @Test
    public void aFolderOnTheDiskIsNeverReplaced() throws IOException {
        importIt(disk.file("papers/one.txt", "1").getParent());
        disk.file("out/papers/of somebody else.txt", "text");

        assertThatThrownBy(() -> export(only(), IfTaken.REPLACE, new RecordingMonitor()))
                .isInstanceOf(FileAlreadyExistsException.class);

        assertThat(TestFolder.tree(out)).containsExactly("papers", "papers/of somebody else.txt");
        assertThat(export(only())).hasFileName("papers (2)");
    }

    @Test
    public void thePlanSaysHowMuchComesInAndWhatIsTaken() throws IOException {
        importIt(disk.file("a/papers/one.txt", "old").getParent());
        importIt(disk.file("a/note.txt", "old"));
        disk.file("b/papers/ONE.txt", "12345");
        disk.file("b/papers/new/one.txt", "123");
        final Path note = disk.file("b/note.txt", "12");

        final ImportPlan plan =
                vault.planImport(vault.root(), List.of(disk.path().resolve("b/papers"), note, disk.file("c", "")));

        assertThat(plan.takenNames())
                .containsExactly(
                        new TakenName("papers/ONE.txt", "ONE (2).txt"), new TakenName("note.txt", "note (2).txt"));
        assertThat(plan.files()).isEqualTo(4);
        assertThat(plan.bytes()).isEqualTo(10);
        assertThat(vault.sizeOf(vault.root())).isEqualTo(new FolderSize(2, 6));
    }

    @Test
    public void thePlanTellsTheNumberThatTheNewFileGets() throws IOException {
        importIt(disk.file("note.txt", "in the vault"));
        importAll(IfTaken.KEEP_BOTH, disk.file("b/note.txt", "in the vault too"));
        disk.file("out/note.txt", "on the disk");
        disk.file("out/note (2).txt", "on the disk too");
        final Entry note = vault.inside(vault.root()).getLast();

        assertThat(vault.planImport(vault.root(), List.of(disk.path().resolve("note.txt")))
                        .takenNames())
                .containsExactly(new TakenName("note.txt", "note (3).txt"));
        final ExportPlan plan = vault.planExport(note, out);
        assertThat(plan.takenNames()).containsExactly(new TakenName("note.txt", "note (3).txt"));
        assertThat(plan.canReplace()).isTrue();
        assertThat(export(note)).hasFileName("note (3).txt");
    }

    @Test
    public void onlyAFileTakesThePlaceOfAFile() throws IOException {
        importIt(disk.file("papers/note.txt", "text").getParent());
        final Entry papers = only();
        final Entry note = vault.inside((VaultFolder) papers).getFirst();
        assertThat(vault.planExport(papers, out).takenNames()).isEmpty();

        disk.file("out/papers", "a file");
        disk.folder("out/note.txt");

        assertThat(vault.planExport(papers, out).canReplace()).isFalse();
        assertThat(vault.planExport(note, out).canReplace()).isFalse();
        assertThatThrownBy(() -> export(papers, IfTaken.REPLACE, new RecordingMonitor()))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(TestFolder.tree(out)).containsExactly("note.txt", "papers");
    }

    @Test
    public void progressIsToldUntilAllIsCopied() throws IOException {
        disk.file("many/one.bin", "x".repeat(3_000_000));
        disk.file("many/two.bin", "y".repeat(1_000_000));
        final RecordingMonitor in = new RecordingMonitor();
        final RecordingMonitor back = new RecordingMonitor();

        final ImportPlan plan =
                vault.planImport(vault.root(), List.of(disk.path().resolve("many")));
        vault.importAll(plan, IfTaken.KEEP_BOTH, in);
        export(only(), IfTaken.KEEP_BOTH, back);

        assertThat(in.told()).isSorted().hasSizeBetween(20, 101).endsWith(1.0);
        assertThat(back.told()).isSorted().hasSizeGreaterThan(2).endsWith(1.0);
    }

    @Test
    public void aCancelledImportBringsInNothingAndTheVaultGoesOn() throws IOException {
        disk.file("many/one.bin", "x".repeat(3_000_000));
        final RecordingMonitor monitor = RecordingMonitor.cancellingAt(0.5);
        final long before = Files.size(location);
        final ImportPlan plan =
                vault.planImport(vault.root(), List.of(disk.path().resolve("many")));

        assertThatThrownBy(() -> vault.importAll(plan, IfTaken.KEEP_BOTH, monitor))
                .isInstanceOf(CopyCancelledException.class);

        assertThat(monitor.told().getLast()).isBetween(0.5, 0.6);
        assertThat(location).hasSize(before);
        assertThat(vault.inside(vault.root())).isEmpty();
        importIt(disk.file("after.txt", "still works"));
        assertThat(export(only())).hasContent("still works");
    }

    @Test
    public void aCancelledExportLeavesNothingBehind() throws IOException {
        importIt(disk.file("big.bin", "x".repeat(5_000_000)));
        final RecordingMonitor monitor = RecordingMonitor.cancellingAt(0.3);

        assertThatThrownBy(() -> export(only(), IfTaken.KEEP_BOTH, monitor)).isInstanceOf(CopyCancelledException.class);

        assertThat(TestFolder.tree(out)).isEmpty();
    }

    @Test
    public void theOpenVaultIsNeverReplacedByAFileInIt() throws IOException {
        importIt(disk.file("backup/vault.locker", "an old vault"));
        final Entry backup = only();
        final ExportPlan plan = vault.planExport(backup, disk.path());

        assertThat(plan.takenNames()).hasSize(1);
        assertThat(plan.canReplace()).isFalse();
        assertThatThrownBy(() -> vault.export(plan, IfTaken.REPLACE, new RecordingMonitor()))
                .isInstanceOf(FileAlreadyExistsException.class);

        vault.addFolder(vault.root(), "after");
        vault.close();
        vault = Vault.open(location, PASSWORD);
        assertThat(vault.inside(vault.root())).extracting(Entry::name).containsExactly("after", "vault.locker");
    }

    @Test
    public void onlyAFileCanTakeThePlaceOfAFile() throws IOException {
        importIt(disk.file("note.txt", "text"));
        final Entry note = only();

        assertThat(vault.planExport(note, out).takenNames()).isEmpty();
        disk.file("out/note.txt", "older");
        assertThat(vault.planExport(note, out).canReplace()).isTrue();
        Files.delete(out.resolve("note.txt"));
        disk.folder("out/note.txt");
        assertThat(vault.planExport(note, out).takenNames()).hasSize(1);
        assertThat(vault.planExport(note, out).canReplace()).isFalse();
    }

    /** The user said yes to the names that were taken in the vault, not to those that come in together. */
    @Test
    public void filesThatComeInTogetherNeverReplaceEachOther() throws IOException {
        importIt(disk.file("old/note.txt", "old"));

        importAll(
                IfTaken.REPLACE,
                disk.file("jan/invoice.txt", "january"),
                disk.file("feb/invoice.txt", "february"),
                disk.file("one/note.txt", "one"),
                disk.file("two/note.txt", "two"));

        assertThat(vault.inside(vault.root()))
                .extracting(Entry::name)
                .containsExactly("invoice (2).txt", "invoice.txt", "note (2).txt", "note.txt");
        export(vault.root());
        assertThat(out.resolve("vault/invoice.txt")).hasContent("january");
        assertThat(out.resolve("vault/invoice (2).txt")).hasContent("february");
        assertThat(out.resolve("vault/note.txt")).hasContent("one");
        assertThat(out.resolve("vault/note (2).txt")).hasContent("two");
    }

    @Test
    public void anImportThatDoesNotFitOnTheDiskIsNotStarted() throws IOException {
        final Path file = disk.file("note.txt", "text");
        final long before = Files.size(location);
        final ImportPlan tooMuch =
                new ImportPlan(vault.root(), List.of(file), 1, Long.MAX_VALUE / 2, List.of(), List.of());

        assertThatThrownBy(() -> vault.importAll(tooMuch, IfTaken.KEEP_BOTH, new RecordingMonitor()))
                .isInstanceOf(FileSystemException.class)
                .hasMessageContaining("not enough room");

        assertThat(location).hasSize(before);
    }

    /** macOS takes these two for one name, the vault does not. */
    @Test
    public void namesThatTheDiskTakesForOneBothComeOut() throws IOException {
        final VaultFolder streets = vault.addFolder(vault.root(), "streets");
        vault.addFolder(streets, "stra\u00dfe");
        vault.addFolder(streets, "strasse");

        final Path exported = export(streets);

        assertThat(exported.toFile().list()).hasSize(2);
    }

    @Test
    public void aNameThatNotEverySystemCanWriteIsChangedAndTold() throws IOException {
        disk.file("10:30/what?.txt", "text");
        disk.file("10:30/fine.txt", "text");

        final ImportPlan plan =
                vault.planImport(vault.root(), List.of(disk.path().resolve("10:30")));
        vault.importAll(plan, IfTaken.KEEP_BOTH, new RecordingMonitor());

        assertThat(plan.changedNames()).containsExactly("10_30", "what_.txt");
        assertThat(TestFolder.tree(export(only()))).containsExactly("fine.txt", "what_.txt");
    }

    /** Finder keeps the icon of a folder in a file called "Icon" and a carriage return. */
    @Test
    public void aNameThatOnlyThisSystemAllowsIsMadeUsable() throws IOException {
        importIt(disk.file("papers/Icon\r", "icon").getParent());

        assertThat(vault.inside((VaultFolder) only())).extracting(Entry::name).containsExactly("Icon_");
    }

    @Test
    public void anExportOfADamagedFileLeavesNothingBehind() throws IOException {
        disk.file("papers/a good one.txt", "good");
        importIt(disk.file("papers/big.bin", "x".repeat((1 << 20) + 10)).getParent());
        try (RandomAccessFile raw = new RandomAccessFile(location.toFile(), "rw")) {
            raw.seek(raw.length() / 2); // in the big file, which is nearly all of the vault
            raw.write(new byte[16]);
        }

        assertThatThrownBy(() -> export(only())).isInstanceOf(DamagedVaultException.class);

        assertThat(TestFolder.tree(out)).isEmpty();
    }

    private void importIt(Path source) throws IOException {
        importAll(IfTaken.KEEP_BOTH, source);
    }

    private void importAll(IfTaken ifTaken, Path... sources) throws IOException {
        vault.importAll(vault.planImport(vault.root(), List.of(sources)), ifTaken, new RecordingMonitor());
    }

    private Path export(Entry entry) throws IOException {
        return export(entry, IfTaken.KEEP_BOTH, new RecordingMonitor());
    }

    private Path export(Entry entry, IfTaken ifTaken, CopyMonitor monitor) throws IOException {
        return vault.export(vault.planExport(entry, out), ifTaken, monitor);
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
