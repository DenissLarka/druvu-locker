package com.druvu.locker.vault;

import java.io.Closeable;
import java.io.IOException;

/**
 * The bytes of the vault file. An interface, so that a test can stop the writing at any point, as a crash would.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
interface Storage extends Closeable {

    long size() throws IOException;

    /** Reads exactly that many bytes, or throws an {@link java.io.EOFException}. */
    byte[] read(long position, int count) throws IOException;

    void write(long position, byte[] bytes) throws IOException;

    /** Returns when everything written so far is on the disk, and would survive a power cut. */
    void flush() throws IOException;
}
