package com.druvu.locker.sealedfile;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Objects;
import javax.crypto.AEADBadTagException;

/**
 * An encrypted file that holds contents and an index of them, and is opened with a password.
 *
 * <p>{@link #store} adds a content; it belongs to the file once an index that names it is {@linkplain #save saved}. A
 * save happens whole or not at all, whenever the app or the machine stops: the new index goes to the end of the file,
 * and only when it is safely on the disk does a header point to it. Until then the index before it is the current one.
 *
 * <p>One thread stores and saves at a time; that is the caller's job. Loading works from any thread, at any time.
 *
 * <p>The key is in this object: to lock the file, close it and let go of the object.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class SealedFile implements Closeable {

    private final Storage storage;
    private final Headers headers;
    private final Contents contents;
    private final PasswordLock passwordLock;
    private final SealingKey vaultKey;
    private final boolean olderSave;
    private long saveNumber;
    private byte[] index;

    private SealedFile(
            Storage storage,
            PasswordLock passwordLock,
            SealingKey vaultKey,
            long saveNumber,
            byte[] index,
            boolean olderSave) {
        this.storage = storage;
        this.headers = new Headers(storage);
        this.contents = new Contents(storage, vaultKey);
        this.passwordLock = passwordLock;
        this.vaultKey = vaultKey;
        this.saveNumber = saveNumber;
        this.index = index;
        this.olderSave = olderSave;
    }

    /**
     * Makes a new file with its first index. It gets its name when it is complete, so a crash leaves no half file
     * there.
     *
     * @throws FileAlreadyExistsException when there is a file already; it is left alone
     */
    public static SealedFile create(Path location, char[] password, byte[] index) throws IOException {
        if (Files.exists(location, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(location.toString());
        }
        final Path folder = Objects.requireNonNull(location.toAbsolutePath().getParent(), "A file is in a folder");
        final Path unfinished = Files.createTempFile(folder, ".locker-", ".new");
        try {
            try (Storage storage = FileStorage.open(unfinished)) {
                final SealingKey vaultKey = SealingKey.random();
                create(storage, PasswordLock.create(password, vaultKey), vaultKey, index);
            }
            Files.move(unfinished, location);
        } finally {
            Files.deleteIfExists(unfinished);
        }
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
        DamagedVaultException damage = new DamagedVaultException("The vault is damaged");
        boolean olderSave = false;
        for (Header header : new Headers(storage).read()) {
            final SealingKey vaultKey = unlocking.vaultKey(header.passwordLock());
            try {
                final byte[] index = readIndex(storage, header, vaultKey);
                return new SealedFile(storage, header.passwordLock(), vaultKey, header.saveNumber(), index, olderSave);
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
        final long nextNumber = saveNumber + 1;
        final byte[] sealed = vaultKey.seal(next, Context.index(nextNumber));
        final IndexPlace place = new IndexPlace(storage.append(sealed), sealed.length);
        storage.flush();
        headers.write(nextNumber, Header.write(passwordLock, nextNumber, place, vaultKey));
        saveNumber = nextNumber;
        index = next.clone();
    }

    /** Adds the bytes to the file, to be named in the next index. */
    public Content store(InputStream source) throws IOException {
        return contents.store(source);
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
