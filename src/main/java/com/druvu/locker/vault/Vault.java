package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.SealedFile;
import com.druvu.locker.sealedfile.VaultException;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.List;

/**
 * An open vault: folders and files in one encrypted file.
 *
 * <p>A change is in the file when its method returns, and happens whole or not at all. The methods may be called from
 * any thread; one change waits for the other. {@link #root} and {@link #inside} answer at once, even while an import
 * runs. All the others take their time on the disk, so never call them from the FX thread.
 *
 * <p>An entry may be from before a change: the methods work on the entry as it is now.
 *
 * <p>To lock the vault, close it and let go of the object: the key is in it.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class Vault implements Closeable {

    private final Path location;
    private final SealedFile file;
    /** Held by the one change that is being made. */
    private final Object changes = new Object();

    private volatile Index index;

    private Vault(Path location, SealedFile file) throws IOException {
        this.location = location;
        this.file = file;
        this.index = IndexFormat.read(file.index());
    }

    /**
     * Makes a new, empty vault.
     *
     * @throws FileAlreadyExistsException when there is a file already; it is left alone
     */
    public static Vault create(Path location, char[] password) throws IOException {
        return new Vault(location, SealedFile.create(location, password, IndexFormat.write(new IndexDraft())));
    }

    /** @throws VaultException when the password is wrong, or the file cannot be read as a vault */
    public static Vault open(Path location, char[] password) throws IOException {
        return new Vault(location, SealedFile.open(location, password));
    }

    /** The newest save was damaged and the one before it was opened: tell the user that the last change is missing. */
    public boolean isOlderSave() {
        return file.isOlderSave();
    }

    /** The folder that holds everything. It cannot be renamed, moved or deleted. */
    public VaultFolder root() {
        return index.root();
    }

    /** What is in the folder, sorted by name. */
    public List<Entry> inside(VaultFolder folder) throws IOException {
        return index.inside(folder);
    }

    /** @throws FileAlreadyExistsException when the name is taken in the folder */
    public VaultFolder addFolder(VaultFolder folder, String name) throws IOException {
        final VaultFolder added = VaultFolder.named(name);
        change(draft -> draft.add(folder, added));
        return added;
    }

    /** @throws FileAlreadyExistsException when the name is taken in its folder */
    public void rename(Entry entry, String name) throws IOException {
        change(draft -> draft.replace(draft.current(entry).renamed(name)));
    }

    /** @throws FileAlreadyExistsException when the name is taken in the other folder */
    public void move(Entry entry, VaultFolder folder) throws IOException {
        change(draft -> draft.move(entry, folder));
    }

    /**
     * Deletes a file, or a folder with everything in it. The encrypted bytes stay in the vault file until a clean-up.
     */
    public void delete(Entry entry) throws IOException {
        change(draft -> draft.remove(entry));
    }

    /**
     * Copies files and folders from the disk into a folder of the vault, all of them or none. A folder that is there
     * already is filled up. Links and the vault's own file are left out.
     */
    public void importInto(VaultFolder folder, List<Path> sources, TakenName takenName) throws IOException {
        change(draft -> {
            final Import running = new Import(file, location, draft, takenName);
            for (Path source : sources) {
                running.copy(source, folder);
            }
        });
    }

    /**
     * Copies a file, or a folder with everything in it, out to a folder on the disk. It appears there under its name
     * only when it is complete and every part of it has passed its check.
     *
     * @return where it is now
     * @throws FileAlreadyExistsException when the name is taken there; nothing is written over
     */
    public Path export(Entry entry, Path directory) throws IOException {
        final Index now = index;
        return new Export(file, now).copy(now.current(entry), directory);
    }

    /** Waits for a change that is being made. */
    @Override
    public void close() throws IOException {
        synchronized (changes) {
            file.close();
        }
    }

    private void change(Change change) throws IOException {
        synchronized (changes) {
            final IndexDraft draft = index.draft();
            change.make(draft);
            file.save(IndexFormat.write(draft));
            index = draft;
        }
    }

    @FunctionalInterface
    private interface Change {
        void make(IndexDraft draft) throws IOException;
    }
}
