package com.druvu.locker.sealedfile;

import java.io.Closeable;
import java.io.IOException;

/**
 * The bytes on the disk. They grow at the end and stay as they are, but for the headers. An interface, so that a test
 * can stop the writing at any point, as a crash would.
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

    /** Returns when everything written so far is on the disk, and would survive a power cut. */
    void flush() throws IOException;
}
