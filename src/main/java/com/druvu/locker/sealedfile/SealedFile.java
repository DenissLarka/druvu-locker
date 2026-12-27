package com.druvu.locker.sealedfile;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import javax.crypto.AEADBadTagException;

/**
 * An encrypted file that holds contents and an index of them, and is opened with a password.
 *
 * <p>{@link #store} adds a content; it belongs to the file once an index that names it is {@linkplain #save saved}. A
 * save happens whole or not at all, whenever the app or the machine stops: the new index goes to the end of the file,
 * and only when it is safely on the disk does a header point to it. Until then the index before it is the current one.
 *
 * <p>One thread at a time works with the file; that is the caller's job.
 *
 * <p>The key is in this object: to lock the file, close it and let go of the object.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class SealedFile implements Closeable {

    private static final System.Logger LOG = System.getLogger(SealedFile.class.getName());

    private final Storage storage;
    private final Headers headers;
    private final Contents contents;
    private final SealingKey vaultKey;
    private final boolean olderSave;
    private PasswordLock passwordLock;
    private long saveNumber;
    /** A header may point to something before this position, and never to anything after it. */
    private long endOfSaved;

    private byte[] index;

    private SealedFile(
            Storage storage,
            PasswordLock passwordLock,
            SealingKey vaultKey,
            long saveNumber,
            byte[] index,
            boolean olderSave)
            throws IOException {
        this.storage = storage;
        this.headers = new Headers(storage);
        this.contents = new Contents(storage, vaultKey);
        this.passwordLock = passwordLock;
        this.vaultKey = vaultKey;
        this.saveNumber = saveNumber;
        this.index = index;
        this.olderSave = olderSave;
        this.endOfSaved = storage.size();
    }

    /**
     * Makes a new file with its first index. It gets its name when it is complete, so a crash leaves no half file
     * there.
     *
     * @throws java.nio.file.FileAlreadyExistsException when there is a file already; it is left alone
     */
    public static SealedFile create(Path location, char[] password, byte[] index) throws IOException {
        final SealingKey vaultKey = SealingKey.random();
        final PasswordLock passwordLock = PasswordLock.create(password, vaultKey);
        FileStorage.create(location, empty -> create(empty, passwordLock, vaultKey, index));
        return open(location, password);
    }

    static SealedFile create(Storage empty, PasswordLock passwordLock, SealingKey vaultKey, byte[] index)
            throws IOException {
        final SealedFile created = new SealedFile(empty, passwordLock, vaultKey, 0, index, false);
        created.headers.reserve();
        created.save(index);
        return created;
    }

    /** @throws VaultException when the password is wrong, or the file cannot be read */
    public static SealedFile open(Path location, char[] password) throws IOException {
        final Storage storage = FileStorage.open(location);
        try {
            return open(storage, passwordLock -> passwordLock.unlock(password));
        } catch (IOException failed) {
            storage.close();
            throw failed;
        }
    }

    static SealedFile open(Storage storage, Unlocking unlocking) throws IOException {
        final List<Header> headers = new Headers(storage).read();
        final PasswordLock passwordLock = headers.getFirst().passwordLock();
        final SealingKey vaultKey = unlocking.vaultKey(passwordLock); // the same one in every header
        DamagedVaultException damage = new DamagedVaultException("The vault is damaged");
        boolean olderSave = false;
        for (Header header : headers) {
            try {
                final byte[] index = readIndex(storage, header, vaultKey);
                final SealedFile opened =
                        new SealedFile(storage, passwordLock, vaultKey, header.saveNumber(), index, olderSave);
                if (!areWholeAndAlike(headers)) {
                    opened.renewOlderHeader();
                }
                return opened;
            } catch (DamagedVaultException damaged) {
                damage = damaged;
                olderSave = true;
            }
        }
        throw damage;
    }

    /** How the vault key is got out of its lock. */
    @FunctionalInterface
    interface Unlocking {
        SealingKey vaultKey(PasswordLock passwordLock) throws WrongPasswordException;
    }

    private static byte[] readIndex(Storage storage, Header header, SealingKey vaultKey) throws IOException {
        final IndexPlace place = header.indexPlace(vaultKey);
        if (place.position() + place.size() > storage.size()) {
            throw new DamagedVaultException("The end of the vault is missing");
        }
        final byte[] sealed = storage.read(place.position(), Math.toIntExact(place.size()));
        try {
            return vaultKey.open(sealed, Context.index(header.saveNumber()));
        } catch (AEADBadTagException changed) {
            throw new DamagedVaultException("The vault's list of files is damaged", changed);
        }
    }

    /** The newest save was damaged, so this is the one before it: the last change is missing. */
    public boolean isOlderSave() {
        return olderSave;
    }

    /** The index of the last save. */
    public byte[] index() {
        return index.clone();
    }

    /** Makes this the current index. When it fails, the one before it stays, and the next save may work. */
    public void save(byte[] next) throws IOException {
        save(next, passwordLock);
    }

    private void save(byte[] next, PasswordLock nextLock) throws IOException {
        final long nextNumber = saveNumber + 1;
        final byte[] sealed = vaultKey.seal(next, Context.index(nextNumber));
        final IndexPlace place = new IndexPlace(storage.append(sealed), sealed.length);
        storage.flush();
        endOfSaved = storage.size(); // before the header is written: one that fails may be on the disk all the same
        headers.write(nextNumber, Header.write(nextLock, nextNumber, place, vaultKey));
        saveNumber = nextNumber;
        passwordLock = nextLock;
        index = next.clone();
    }

    /**
     * Makes the new password the one that opens the file.
     *
     * <p>A copy of the file from before still opens with the old password. It holds the same vault key, so whoever has
     * such a copy and its password can read this file too.
     *
     * @throws WrongPasswordException when the current password is not the right one; nothing is changed
     */
    public void changePassword(char[] current, char[] next) throws IOException {
        passwordLock.unlock(current);
        save(index, PasswordLock.create(next, vaultKey)); // from here on the new password is the one
        renewOlderHeader();
    }

    /**
     * Saves once more, which writes over the older header: after a password change it still has the old lock, after a
     * crash it may be half written, with a part of an old lock in it. What was saved before is safe already, so a
     * failure here fails nothing: the next save, or the next open, does the same.
     */
    private void renewOlderHeader() {
        try {
            save(index);
        } catch (IOException failed) {
            LOG.log(System.Logger.Level.WARNING, "The older header could not be renewed", failed);
        }
    }

    private static boolean areWholeAndAlike(List<Header> headers) {
        return headers.size() == Headers.COUNT
                && headers.getFirst().passwordLock().isSameAs(headers.getLast().passwordLock());
    }

    /** How many bytes of the file nothing uses any more, when these are the contents in use. */
    public long deadSpace(Collection<Content> used) throws IOException {
        final long contentsSize = used.stream().mapToLong(Contents::sealedSize).sum();
        return storage.size() - Headers.SIZE - index.length - SealingKey.OVERHEAD - contentsSize;
    }

    /** The size of the whole file. */
    public long size() throws IOException {
        return storage.size();
    }

    /**
     * Writes the file anew with only the contents that stay, whole or not at all. It needs room on the disk for both
     * files, and time: every content is copied. The contents from before are worth nothing afterwards.
     *
     * @throws IOException when it failed. The file is as it was, and in most cases still open.
     */
    public void cleanUp(CleanUp cleanUp) throws IOException {
        final SealedFile clean = storage.rewrite(empty -> {
            final SealedFile rewritten = new SealedFile(empty, passwordLock, vaultKey, saveNumber, index, false);
            rewritten.headers.reserve();
            rewritten.save(cleanUp.keep(content -> contents.copy(content, empty)));
            return rewritten;
        });
        saveNumber = clean.saveNumber;
        index = clean.index;
        endOfSaved = clean.endOfSaved;
    }

    /** Adds the bytes to the file, to be named in the next index. */
    public Content store(InputStream source) throws IOException {
        return contents.store(source);
    }

    /**
     * Gives back the room of all that came into the file since the last save, when it is not going to be saved. The
     * contents stored since then are worth nothing afterwards. A failure here is no reason to fail: the file is only
     * larger than it could be, until a clean-up.
     */
    public void dropUnsaved() {
        try {
            if (storage.size() > endOfSaved) {
                storage.cutTo(endOfSaved);
            }
        } catch (IOException failed) {
            LOG.log(System.Logger.Level.WARNING, "What was not saved is still in the file", failed);
        }
    }

    /**
     * Writes the bytes of a content to the target.
     *
     * @throws DamagedVaultException at the first damaged part; what was written before it is good, but not complete
     */
    public void load(Content content, OutputStream target) throws IOException {
        contents.load(content, target);
    }

    @Override
    public void close() throws IOException {
        storage.close();
    }
}
