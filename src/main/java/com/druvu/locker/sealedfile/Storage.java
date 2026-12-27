package com.druvu.locker.sealedfile;

import java.io.Closeable;
import java.io.IOException;

/**
 * The bytes on the disk. They grow at the end and stay as they are, but for the headers and for what was added in vain.
 * An interface, so that a test can stop the writing at any point, as a crash would.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
interface Storage extends Closeable {

    long size() throws IOException;

    /** Reads exactly that many bytes, or throws an {@link java.io.EOFException}. */
    byte[] read(long position, int count) throws IOException;

    /**
     * Adds the bytes at the end.
     *
     * @return the position of the first one
     */
    long append(byte[] bytes) throws IOException;

    /** Writes over bytes that are there. Only for the {@link Headers}: a crash may leave the bytes half written. */
    void overwrite(long position, byte[] bytes) throws IOException;

    /** Takes away all bytes from this size on. */
    void cutTo(long size) throws IOException;

    /**
     * Puts new bytes in the place of all that is here, whole or not at all.
     *
     * <p>When it fails, the old bytes are still here. Should it fail with the new ones already in place, the storage is
     * closed: whoever goes on with what they know of the old bytes would write into the wrong places.
     *
     * @param filling writes them, while the old ones can still be read
     * @return what the filling returned
     */
    <T> T rewrite(Filling<T> filling) throws IOException;

    /** Writes into an empty storage. */
    @FunctionalInterface
    interface Filling<T> {
        T fill(Storage empty) throws IOException;
    }

    /** Returns when everything written so far is on the disk, and would survive a power cut. */
    void flush() throws IOException;
}
