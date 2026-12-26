package com.druvu.locker.vault;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import javax.crypto.AEADBadTagException;

/**
 * The vault as a file: two headers, then sealed contents and indexes in the order they were written.
 *
 * <p>Nothing but the headers is ever written over. A save adds the new index at the end, waits until it is on the disk,
 * and then writes the older of the two headers, which makes the new index the current one. So whenever the app or the
 * machine stops, one good header points to a whole index: the one before the save, or the one after it.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class SealedFile implements Closeable {

    /** A file is sealed in chunks of this size, so that a big one never has to fit in memory. */
    static final int CHUNK_SIZE = 1 << 20;

    private static final int HEADERS = 2;

    private final Storage storage;
    private final PasswordLock passwordLock;
    private final SealingKey vaultKey;
    private final boolean olderSave;
    private long saveNumber;
    /** Read by any thread, and changed only by the one that saves. */
    private volatile Index index;

    private SealedFile(
            Storage storage,
            PasswordLock passwordLock,
            SealingKey vaultKey,
            long saveNumber,
            Index index,
            boolean olderSave) {
        this.storage = storage;
        this.passwordLock = passwordLock;
        this.vaultKey = vaultKey;
        this.saveNumber = saveNumber;
        this.index = index;
        this.olderSave = olderSave;
    }

    /** Writes an empty vault with a new vault key. */
    static SealedFile create(Storage storage, char[] password) throws IOException {
        final SealingKey vaultKey = SealingKey.random();
        final PasswordLock passwordLock = PasswordLock.create(password, vaultKey);
        final SealedFile created = new SealedFile(storage, passwordLock, vaultKey, 0, new Index(), false);
        created.save(created.index);
        return created;
    }

    static SealedFile open(Storage storage, char[] password) throws IOException {
        DamagedVaultException damage = new DamagedVaultException("The vault is damaged");
        boolean olderSave = false;
        for (Header header : goodHeaders(storage)) {
            final SealingKey vaultKey = header.passwordLock().unlock(password);
            try {
                final Index index = readIndex(storage, header, vaultKey);
                return new SealedFile(storage, header.passwordLock(), vaultKey, header.saveNumber(), index, olderSave);
            } catch (DamagedVaultException damaged) {
                damage = damaged;
                olderSave = true;
            }
        }
        throw damage;
    }

    /** The current header first; the other one after it, unless a crash left it half written. */
    private static List<Header> goodHeaders(Storage storage) throws IOException {
        final List<Header> good = new ArrayList<>();
        DamagedVaultException damage = new DamagedVaultException("This is not a vault");
        for (int i = 0; i < HEADERS; i++) {
            try {
                good.add(Header.read(storage.read((long) i * Header.SIZE, Header.SIZE)));
            } catch (DamagedVaultException damaged) {
                damage = damaged;
            } catch (EOFException tooShort) {
                damage = new DamagedVaultException("This is not a vault", tooShort);
            }
        }
        if (good.isEmpty()) {
            throw damage;
        }
        good.sort(Comparator.comparingLong(Header::saveNumber).reversed());
        return good;
    }

    private static Index readIndex(Storage storage, Header header, SealingKey vaultKey) throws IOException {
        final IndexPlace place = header.indexPlace(vaultKey);
        if (place.position() + place.size() > storage.size()) {
            throw new DamagedVaultException("The end of the vault is missing");
        }
        final byte[] sealed = storage.read(place.position(), Math.toIntExact(place.size()));
        try {
            return Index.fromBytes(vaultKey.open(sealed, indexContext(header.saveNumber())));
        } catch (AEADBadTagException changed) {
            throw new DamagedVaultException("The vault's list of files is damaged", changed);
        }
    }

    Index index() {
        return index;
    }

    /** The newest save was damaged, so this is the one before it: the last change is missing. */
    boolean isOlderSave() {
        return olderSave;
    }

    /** Makes the index the current one. When it fails, the index before it stays. */
    void save(Index next) throws IOException {
        final long nextNumber = saveNumber + 1;
        final byte[] sealed = vaultKey.seal(next.toBytes(), indexContext(nextNumber));
        final IndexPlace place = new IndexPlace(end(), sealed.length);
        storage.write(place.position(), sealed);
        storage.flush();
        // The two headers take turns, so this one is always the older of them.
        storage.write(nextNumber % HEADERS * Header.SIZE, Header.write(passwordLock, nextNumber, place, vaultKey));
        storage.flush();
        saveNumber = nextNumber;
        index = next;
    }

    /** Adds the bytes at the end of the file. They belong to the vault once an index that names them is saved. */
    Content store(InputStream source) throws IOException {
        final UUID id = UUID.randomUUID();
        final long start = end();
        long position = start;
        long size = 0;
        long number = 0;
        for (byte[] chunk = source.readNBytes(CHUNK_SIZE); chunk.length > 0; chunk = source.readNBytes(CHUNK_SIZE)) {
            final byte[] sealed = vaultKey.seal(chunk, chunkContext(id, number));
            storage.write(position, sealed);
            position += sealed.length;
            size += chunk.length;
            number++;
        }
        return new Content(id, start, size);
    }

    /** Writes the bytes out, each chunk once it has passed its check. */
    void load(Content content, OutputStream target) throws IOException {
        long position = content.position();
        long left = content.size();
        for (long number = 0; left > 0; number++) {
            final int size = (int) Math.min(CHUNK_SIZE, left);
            try {
                final byte[] sealed = storage.read(position, size + SealingKey.OVERHEAD);
                target.write(vaultKey.open(sealed, chunkContext(content.id(), number)));
                position += sealed.length;
            } catch (AEADBadTagException | EOFException damaged) {
                throw new DamagedVaultException("A part of the file is damaged", damaged);
            }
            left -= size;
        }
    }

    @Override
    public void close() throws IOException {
        storage.close();
    }

    private long end() throws IOException {
        return Math.max(storage.size(), (long) HEADERS * Header.SIZE);
    }

    private static byte[] indexContext(long saveNumber) {
        return ByteBuffer.allocate(5 + Long.BYTES)
                .put("index".getBytes(StandardCharsets.US_ASCII))
                .putLong(saveNumber)
                .array();
    }

    private static byte[] chunkContext(UUID content, long number) {
        return ByteBuffer.allocate(5 + 3 * Long.BYTES)
                .put("chunk".getBytes(StandardCharsets.US_ASCII))
                .putLong(content.getMostSignificantBits())
                .putLong(content.getLeastSignificantBits())
                .putLong(number)
                .array();
    }
}
