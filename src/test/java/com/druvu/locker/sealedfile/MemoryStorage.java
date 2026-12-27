package com.druvu.locker.sealedfile;

import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;

/** A file in memory, for tests that damage its bytes or stop the writing. */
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
    public final long append(byte[] added) throws IOException {
        final long end = size();
        write(end, added);
        return end;
    }

    @Override
    public final void overwrite(long position, byte[] written) throws IOException {
        if (position + written.length > size()) {
            throw new IllegalArgumentException("Nothing is there yet to write over");
        }
        write(position, written);
    }

    @Override
    public <T> T rewrite(Filling<T> filling) throws IOException {
        final MemoryStorage fresh = new MemoryStorage();
        final T filled = filling.fill(fresh);
        bytes = fresh.bytes;
        return filled;
    }

    /** Both ways of writing end up here. */
    void write(long position, byte[] written) throws IOException {
        put(position, written);
    }

    /** Puts the bytes where a disk would; a gap before them is zeros. */
    final void put(long position, byte[] written) {
        if (position + written.length > bytes.length) {
            bytes = Arrays.copyOf(bytes, (int) position + written.length);
        }
        System.arraycopy(written, 0, bytes, (int) position, written.length);
    }

    @Override
    public void flush() throws IOException {
        // memory has nothing to wait for
    }

    @Override
    public void close() {
        // the bytes stay, so that a test can open them again
    }

    void flipABit(long position) {
        bytes[(int) position] ^= 1;
    }

    @Override
    public void cutTo(long size) {
        bytes = Arrays.copyOf(bytes, (int) Math.min(size, bytes.length));
    }
}
