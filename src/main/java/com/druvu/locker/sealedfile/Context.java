package com.druvu.locker.sealedfile;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.crypto.Cipher;

/**
 * Says what a sealed piece is: which chunk of which content, the index of which save, which part of the header. It is
 * not stored with the piece, but the piece opens only with the same one, so no piece can stand in for another.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Context {

    private final byte[] bytes;

    private Context(byte[] bytes) {
        this.bytes = bytes;
    }

    static Context index(long saveNumber) {
        return new Context(labelled("index", Long.BYTES).putLong(saveNumber).array());
    }

    static Context chunk(UUID content, long number) {
        return new Context(labelled("chunk", 3 * Long.BYTES)
                .putLong(content.getMostSignificantBits())
                .putLong(content.getLeastSignificantBits())
                .putLong(number)
                .array());
    }

    /** For a sealed part of the header: the readable bytes it belongs to, which nobody can then change unnoticed. */
    static Context headerBytes(byte[] readable) {
        return new Context(readable.clone());
    }

    void addTo(Cipher cipher) {
        cipher.updateAAD(bytes);
    }

    private static ByteBuffer labelled(String label, int size) {
        final byte[] labelBytes = label.getBytes(StandardCharsets.US_ASCII);
        return ByteBuffer.allocate(labelBytes.length + size).put(labelBytes);
    }
}
