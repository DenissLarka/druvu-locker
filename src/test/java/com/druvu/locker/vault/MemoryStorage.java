package com.druvu.locker.vault;

import java.io.EOFException;
import java.util.Arrays;

/** A vault file in memory, for tests that look at its bytes or damage them. */
class MemoryStorage implements Storage {

    private byte[] bytes = new byte[0];

    @Override
    public long size() {
        return bytes.length;
    }

    @Override
    public byte[] read(long position, int count) throws EOFException {
        if (position + count > bytes.length) {
            throw new EOFException();
        }
        return Arrays.copyOfRange(bytes, (int) position, (int) position + count);
    }

    @Override
    public void write(long position, byte[] written) {
        if (position + written.length > bytes.length) {
            bytes = Arrays.copyOf(bytes, (int) position + written.length);
        }
        System.arraycopy(written, 0, bytes, (int) position, written.length);
    }

    @Override
    public void flush() {
        // memory has nothing to wait for
    }

    @Override
    public void close() {
        // the bytes stay, so that a test can open the vault again
    }

    void flipABit(long position) {
        bytes[(int) position] ^= 1;
    }

    void cutTo(long size) {
        bytes = Arrays.copyOf(bytes, (int) size);
    }
}
