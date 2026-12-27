package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.SealedFile;
import com.druvu.locker.sealedfile.VaultException;
import com.druvu.locker.sealedfile.WrongPasswordException;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * An open vault: folders and files in one encrypted file.
 *
 * <p>A change is in the file when its method returns, and happens whole or not at all. The methods may be called from
 * any thread; one change waits for the other. {@link #root}, {@link #inside} and {@link #sizeOf} answer at once, even
 * while an import runs. All the others take their time on the disk, so never call them from the FX thread.
 *
 * <p>An entry may be from before a change: the methods work on the entry as it is now.
 *
 * <p>To lock the vault, close it and let go of the object: the key is in it.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class Vault implements Closeable {

    private static final System.Logger LOG = System.getLogger(Vault.class.getName());

    /** What an import leaves free on the disk, for the saves after it. */
    private static final long ROOM_TO_SPARE = 64L << 20;

    private final Path location;
    private final SealedFile file;
    /** Held by the one method that works with the file. */
    private final Object working = new Object();

    private volatile Index index;

    private Vault(Path location, SealedFile file, Index index) {
        this.location = location;
        this.file = file;
        this.index = index;
    }

    /**
     * Makes a new, empty vault.
     *
     * @throws FileAlreadyExistsException when there is a file already; it is left alone
     */
    public static Vault create(Path location, char[] password) throws IOException {
        return over(location, SealedFile.create(location, password, IndexFormat.write(new IndexDraft())));
    }

    /**
     * Opens a vault, and cleans it up when more than half of it is dead space.
     *
     * @throws VaultException when the password is wrong, or the file cannot be read as a vault
     */
    public static Vault open(Path location, char[] password) throws IOException {
        final Vault opened = openAsItIs(location, password);
        if (!opened.space().isCleanUpDue()) {
            return opened;
        }
        try {
            opened.cleanUp();
            return opened;
        } catch (IOException failed) {
            // Only larger than it could be: no reason not to open it.
            LOG.log(System.Logger.Level.WARNING, "The clean-up of the vault failed", failed);
            opened.close();
            return openAsItIs(location, password);
        }
    }

    private static Vault openAsItIs(Path location, char[] password) throws IOException {
        return over(location, SealedFile.open(location, password));
    }

    private static Vault over(Path location, SealedFile file) throws IOException {
        try {
            return new Vault(location, file, IndexFormat.read(file.index()));
        } catch (IOException unreadable) {
            file.close(); // or the next try finds it in use
            throw unreadable;
        }
    }

    /** The newest save was damaged and the one before it was opened: tell the user that the last change is missing. */
    public boolean isOlderSave() {
        return file.isOlderSave();
    }

    /** The top level: the folder that holds everything. It cannot be renamed, moved or deleted. */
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

    /** How much is in the folder and below it. */
    public FolderSize sizeOf(VaultFolder folder) throws IOException {
        return sizeOf(index, folder);
    }

    /**
     * Looks at what an import would bring in, without copying anything: how much it is, and which names are taken.
     * Links and the vault's own file are left out.
     */
    public ImportPlan planImport(VaultFolder folder, List<Path> sources) throws IOException {
        return new ImportPlanner(index).plan(new DiskWalk(location), sources, folder);
    }

    /**
     * Copies the files and folders of the plan into the vault, all of them or none. A folder that is there already is
     * filled up. {@link IfTaken#KEEP_BOTH} never loses a file, so it is the one to take when no name was taken.
     *
     * @throws CopyCancelledException when the monitor ended it
     */
    public void importAll(ImportPlan plan, IfTaken ifTaken, CopyMonitor monitor) throws IOException {
        change(draft -> {
            checkRoomFor(plan.bytes());
            final Import running = new Import(file, draft, ifTaken, new CopyProgress(monitor, plan.bytes()));
            final DiskWalk walk = new DiskWalk(location);
            for (Path source : plan.sources()) {
                walk.walk(source, plan.folder(), running);
            }
        });
    }

    /**
     * Looks at what an export would do in this folder on the disk, without copying anything: whether the name is taken.
     */
    public ExportPlan planExport(Entry entry, Path directory) throws IOException {
        return Export.plan(index.current(entry), directory, location);
    }

    /**
     * Copies the file of the plan, or the folder with everything in it, out to the disk. It appears there under its
     * name only when it is complete and every part of it has passed its check.
     *
     * @param ifTaken what to do when the name is taken there. {@link IfTaken#REPLACE} replaces a file, never a folder
     * @return where it is now
     * @throws CopyCancelledException when the monitor ended it
     */
    public Path export(ExportPlan plan, IfTaken ifTaken, CopyMonitor monitor) throws IOException {
        synchronized (working) {
            final Entry current = index.current(plan.entry());
            final CopyProgress progress =
                    new CopyProgress(monitor, sizeOf(index, current).bytes());
            return new Export(file, location, index, progress).copy(current, plan.directory(), ifTaken);
        }
    }

    /** @throws WrongPasswordException when the current password is not the right one; nothing is changed */
    public void changePassword(char[] current, char[] next) throws IOException {
        synchronized (working) {
            file.changePassword(current, next);
        }
    }

    public Space space() throws IOException {
        synchronized (working) {
            return new Space(file.size(), file.deadSpace(index.contents()));
        }
    }

    /** Frees the dead space. It copies every file in the vault, and needs that much room on the disk while it runs. */
    public void cleanUp() throws IOException {
        synchronized (working) {
            final IndexDraft draft = index.draft();
            file.cleanUp(copier -> {
                draft.moveContents(copier);
                return IndexFormat.write(draft);
            });
            index = draft;
        }
    }

    /** Waits for the method that is working with the file. */
    @Override
    public void close() throws IOException {
        synchronized (working) {
            file.close();
        }
    }

    private static FolderSize sizeOf(Index index, Entry entry) throws IOException {
        return switch (entry) {
            case VaultFile file -> new FolderSize(1, file.size());
            case VaultFolder folder -> {
                FolderSize size = FolderSize.EMPTY;
                for (Entry inside : index.inside(folder)) {
                    size = size.plus(sizeOf(index, inside));
                }
                yield size;
            }
        };
    }

    /** A full disk would stop every later change too, a deletion and a clean-up among them. */
    private void checkRoomFor(long bytes) throws IOException {
        if (Files.getFileStore(location).getUsableSpace() - ROOM_TO_SPARE < bytes) {
            throw new FileSystemException(location.toString(), null, "There is not enough room on the disk");
        }
    }

    private void change(Change change) throws IOException {
        synchronized (working) {
            final IndexDraft draft = index.draft();
            boolean isSaved = false;
            try {
                change.make(draft);
                file.save(IndexFormat.write(draft));
                isSaved = true;
            } finally {
                if (!isSaved) {
                    file.dropUnsaved(); // or a cancelled import would take its room until a clean-up
                }
            }
            index = draft;
        }
    }

    @FunctionalInterface
    private interface Change {
        void make(IndexDraft draft) throws IOException;
    }
}
