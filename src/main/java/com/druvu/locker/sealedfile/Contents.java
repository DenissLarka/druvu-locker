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
        long position = content.position();
        long left = content.size();
        for (long number = 0; left > 0; number++) {
            final int size = (int) Math.min(CHUNK_SIZE, left);
            final int sealedSize = size + SealingKey.OVERHEAD;
            target.write(open(position, sealedSize, Context.chunk(content.id(), number)));
            position += sealedSize;
            left -= size;
        }
    }

    private byte[] open(long position, int sealedSize, Context context) throws IOException {
        try {
            return vaultKey.open(storage.read(position, sealedSize), context);
        } catch (AEADBadTagException | EOFException damaged) {
            throw new DamagedVaultException("A part of the file is damaged", damaged);
        }
    }
}
