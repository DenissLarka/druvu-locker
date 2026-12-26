package com.druvu.locker.sealedfile;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;
import javax.crypto.AEADBadTagException;

/**
 * The contents in the file. Each is cut into chunks that are sealed one by one, so that a big one never has to fit in
 * memory, and damage is found before any byte of its chunk is given out.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Contents {

    static final int CHUNK_SIZE = 1 << 20;

    private final Storage storage;
    private final SealingKey vaultKey;

    Contents(Storage storage, SealingKey vaultKey) {
        this.storage = storage;
        this.vaultKey = vaultKey;
    }

    Content store(InputStream source) throws IOException {
        final UUID id = UUID.randomUUID();
        final long position = storage.size();
        long size = 0;
        long number = 0;
        for (byte[] chunk = source.readNBytes(CHUNK_SIZE); chunk.length > 0; chunk = source.readNBytes(CHUNK_SIZE)) {
            storage.append(vaultKey.seal(chunk, Context.chunk(id, number)));
            size += chunk.length;
            number++;
        }
        return new Content(id, position, size);
    }

    void load(Content content, OutputStream target) throws IOException {
        eachChunk(content, (number, sealed) -> {
            try {
                target.write(vaultKey.open(sealed, Context.chunk(content.id(), number)));
            } catch (AEADBadTagException changed) {
                throw new DamagedVaultException("A part of the file is damaged", changed);
            }
        });
    }

    /** Copies the sealed chunks as they are to the end of another storage. */
    Content copy(Content content, Storage target) throws IOException {
        final Content copy = content.movedTo(target.size());
        eachChunk(content, (number, sealed) -> target.append(sealed));
        return copy;
    }

    /** How many bytes of the file a content takes, sealed. */
    static long sealedSize(Content content) {
        final long chunks = Math.ceilDiv(content.size(), CHUNK_SIZE);
        return content.size() + chunks * SealingKey.OVERHEAD;
    }

    private void eachChunk(Content content, ChunkAction action) throws IOException {
        long position = content.position();
        long left = content.size();
        for (long number = 0; left > 0; number++) {
            final int size = (int) Math.min(CHUNK_SIZE, left);
            final byte[] sealed = readChunk(position, size + SealingKey.OVERHEAD);
            action.take(number, sealed);
            position += sealed.length;
            left -= size;
        }
    }

    private byte[] readChunk(long position, int sealedSize) throws IOException {
        try {
            return storage.read(position, sealedSize);
        } catch (EOFException missing) {
            throw new DamagedVaultException("A part of the file is missing", missing);
        }
    }

    @FunctionalInterface
    private interface ChunkAction {
        void take(long number, byte[] sealed) throws IOException;
    }
}
