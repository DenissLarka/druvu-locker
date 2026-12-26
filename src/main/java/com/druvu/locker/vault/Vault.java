package com.druvu.locker.vault;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * An open vault: files and folders in one encrypted file.
 *
 * <p>Every change is in the file when its method returns, and either happens whole or not at all. The methods may be
 * called from any thread. All but {@link #inside} take their time on the disk, so never call them from the FX thread;
 * one change waits for the other.
 *
 * <p>To lock the vault, close it and let go of the object: the key is in it.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class Vault implements Closeable {

    /** The folder that holds everything. */
    public static final UUID ROOT = Index.ROOT;

    private final Path location;
    private final SealedFile file;
    /** Held by the one change that is being made. */
    private final Object changes = new Object();

    private Vault(Path location, SealedFile file) {
        this.location = location;
        this.file = file;
    }

    /** @throws FileAlreadyExistsException when there is a file already; it is left alone */
    public static Vault create(Path location, char[] password) throws IOException {
        final Storage storage = FileStorage.create(location);
        try {
            return new Vault(location, SealedFile.create(storage, password));
        } catch (IOException failed) {
            storage.close();
            Files.delete(location);
            throw failed;
        }
    }

    /** @throws VaultException when the password is wrong, or the file cannot be read as a vault */
    public static Vault open(Path location, char[] password) throws IOException {
        final Storage storage = FileStorage.open(location);
        try {
            return new Vault(location, SealedFile.open(storage, password));
        } catch (IOException failed) {
            storage.close();
            throw failed;
        }
    }

    /** The newest save was damaged and the one before it was opened: tell the user that the last change is missing. */
    public boolean isOlderSave() {
        return file.isOlderSave();
    }

    /** What is in the folder, sorted by name. Never waits, not even for an import that runs. */
    public List<Entry> inside(UUID folder) throws IOException {
        return file.index().inside(folder);
    }

    /** @throws FileAlreadyExistsException when the name is taken in that folder */
    public VaultFolder addFolder(UUID folder, String name) throws IOException {
        final VaultFolder added = new VaultFolder(UUID.randomUUID(), folder, name);
        change(next -> next.add(added));
        return added;
    }

    /** @throws FileAlreadyExistsException when the name is taken in the same folder */
    public void rename(UUID id, String name) throws IOException {
        change(next -> {
            final Entry before = next.get(id);
            next.replace(placed(before, before.folder(), name));
        });
    }

    /** @throws FileAlreadyExistsException when the name is taken in the other folder */
    public void move(UUID id, UUID folder) throws IOException {
        change(next -> {
            final Entry before = next.get(id);
            next.replace(placed(before, folder, before.name()));
        });
    }

    private static Entry placed(Entry entry, UUID folder, String name) {
        return switch (entry) {
            case VaultFolder it -> new VaultFolder(it.id(), folder, name);
            case VaultFile it -> new VaultFile(it.id(), folder, name, it.added(), it.changed(), it.content());
        };
    }

    /**
     * Deletes a file, or a folder with everything in it. The encrypted bytes stay in the vault file until a clean-up.
     */
    public void delete(UUID id) throws IOException {
        change(next -> next.remove(id));
    }

    /**
     * Copies files and folders from the disk into a folder of the vault, all of them or none. A folder that is there
     * already is filled up. Links and the vault's own file are left out.
     */
    public void importFrom(List<Path> sources, UUID folder, TakenName takenName) throws IOException {
        change(next -> {
            for (Path source : sources) {
                importOne(source, folder, takenName, next);
            }
        });
    }

    /** Makes a change on a copy of the index, which becomes the current one when it is saved. */
    private void change(Change change) throws IOException {
        synchronized (changes) {
            final Index next = file.index().copy();
            change.make(next);
            file.save(next);
        }
    }

    @FunctionalInterface
    private interface Change {
        void make(Index next) throws IOException;
    }

    private void importOne(Path source, UUID folder, TakenName takenName, Index next) throws IOException {
        final BasicFileAttributes kind =
                Files.readAttributes(source, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        final Path fileName = source.getFileName();
        if (fileName == null) {
            throw new IOException("A whole disk cannot be imported: " + source);
        }
        final String name = fileName.toString();
        if (kind.isDirectory()) {
            final UUID target = folderFor(name, folder, next);
            try (DirectoryStream<Path> inside = Files.newDirectoryStream(source)) {
                for (Path child : inside) {
                    importOne(child, target, takenName, next);
                }
            }
        } else if (kind.isRegularFile() && !Files.isSameFile(source, location)) {
            importFile(source, name, folder, takenName, next);
        }
    }

    private static UUID folderFor(String name, UUID folder, Index next) throws IOException {
        final Optional<Entry> taken = next.named(folder, name);
        if (taken.isPresent() && taken.get() instanceof VaultFolder existing) {
            return existing.id();
        }
        final VaultFolder added = new VaultFolder(UUID.randomUUID(), folder, next.freeName(folder, name));
        next.add(added);
        return added.id();
    }

    private void importFile(Path source, String name, UUID folder, TakenName takenName, Index next) throws IOException {
        final Instant changed = Files.getLastModifiedTime(source).toInstant();
        final Content content;
        try (InputStream bytes = Files.newInputStream(source)) {
            content = file.store(bytes);
        }
        final Optional<Entry> taken = next.named(folder, name);
        if (takenName == TakenName.REPLACE && taken.isPresent() && taken.get() instanceof VaultFile old) {
            next.replace(new VaultFile(old.id(), folder, old.name(), Instant.now(), changed, content));
        } else {
            final String free = next.freeName(folder, name);
            next.add(new VaultFile(UUID.randomUUID(), folder, free, Instant.now(), changed, content));
        }
    }

    /**
     * Copies a file, or a folder with everything in it, out to a folder on the disk. It appears there under its name
     * only when it is complete and every part of it has passed its check.
     *
     * @return where it is now
     * @throws FileAlreadyExistsException when the name is taken there; nothing is written over
     */
    public Path exportTo(UUID id, Path directory) throws IOException {
        final Index current = file.index();
        final Entry entry = current.get(id);
        final Path target = directory.resolve(entry.name());
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        final Path unfinished = Files.createTempDirectory(directory, ".locker-export-");
        try {
            return Files.move(exportOne(entry, unfinished, current), target);
        } finally {
            deleteAll(unfinished);
        }
    }

    private Path exportOne(Entry entry, Path directory, Index current) throws IOException {
        final Path target = directory.resolve(entry.name());
        switch (entry) {
            case VaultFolder folder -> {
                Files.createDirectory(target);
                for (Entry inside : current.inside(folder.id())) {
                    exportOne(inside, target, current);
                }
            }
            case VaultFile vaultFile -> {
                try (OutputStream bytes = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                    file.load(vaultFile.content(), bytes);
                }
                Files.setLastModifiedTime(target, FileTime.from(vaultFile.changed()));
            }
        }
        return target;
    }

    private static void deleteAll(Path path) throws IOException {
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            try (DirectoryStream<Path> inside = Files.newDirectoryStream(path)) {
                for (Path child : inside) {
                    deleteAll(child);
                }
            }
        }
        Files.delete(path);
    }

    /** Waits for a change that is being made. */
    @Override
    public void close() throws IOException {
        synchronized (changes) {
            file.close();
        }
    }
}
