package com.druvu.locker.ui;

import com.druvu.locker.TestFolder;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.IfTaken;
import com.druvu.locker.vault.RecordingMonitor;
import com.druvu.locker.vault.Vault;
import com.druvu.locker.vault.VaultFolder;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * An open vault for one test, with a disk to copy from and to.
 *
 * @param disk a folder that nothing else uses
 */
record TestVault(TestFolder disk, Vault vault) implements AutoCloseable {

    private static final long TAKES_LONG = 8_000_000_000L;

    /** Makes a vault with these files in it, given as "Contracts/lease.pdf". What they hold is that path. */
    static TestVault with(String... files) throws IOException {
        final TestFolder disk = TestFolder.create();
        final Vault vault = Vault.create(disk.path().resolve("vault.locker"), "correct horse battery".toCharArray());
        final TestVault filled = new TestVault(disk, vault);
        for (String file : files) {
            disk.file("before/" + file, file);
        }
        try (Stream<Path> before = Files.list(disk.folder("before"))) {
            filled.add(before.toList());
        }
        return filled;
    }

    VaultFolder root() {
        return vault.root();
    }

    /** The entry at a path such as "Contracts/lease.pdf". */
    Entry entry(String path) throws IOException {
        Entry entry = root();
        for (String name : path.split("/")) {
            entry = vault.inside((VaultFolder) entry).stream()
                    .filter(each -> each.name().equals(name))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("The vault has no " + path));
        }
        return entry;
    }

    VaultFolder folder(String path) throws IOException {
        return (VaultFolder) entry(path);
    }

    /** The names in a folder. */
    List<String> names(VaultFolder folder) throws IOException {
        return vault.inside(folder).stream().map(Entry::name).toList();
    }

    /** A file on the disk whose copy does not end before the test has looked at it. It takes no room itself. */
    Path endlessFile(String name) throws IOException {
        final Path file = disk.file(name, "");
        try (RandomAccessFile sparse = new RandomAccessFile(file.toFile(), "rw")) {
            sparse.setLength(TAKES_LONG);
        }
        return file;
    }

    @Override
    public void close() throws IOException {
        vault.close();
        disk.close();
    }

    private void add(List<Path> sources) throws IOException {
        vault.importAll(vault.planImport(root(), sources), IfTaken.KEEP_BOTH, new RecordingMonitor());
    }
}
