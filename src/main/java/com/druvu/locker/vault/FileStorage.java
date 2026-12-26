package com.druvu.locker.vault;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * The vault file on the disk, held by one app at a time.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class FileStorage implements Storage {

    /** Far beyond any vault's end: Windows keeps other programs, such as a backup, from reading locked bytes. */
    private static final long LOCKED_BYTE = Long.MAX_VALUE - 1;

    private final FileChannel channel;

    private FileStorage(FileChannel channel) {
        this.channel = channel;
    }

    /** @throws java.nio.file.FileAlreadyExistsException when there is a file already */
    static FileStorage create(Path file) throws IOException {
        return hold(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.READ, StandardOpenOption.WRITE);
    }

    static FileStorage open(Path file) throws IOException {
        return hold(file, StandardOpenOption.READ, StandardOpenOption.WRITE);
    }

    private static FileStorage hold(Path file, OpenOption... options) throws IOException {
        final FileChannel channel = FileChannel.open(file, options);
        if (!isLocked(channel)) {
            channel.close();
            throw new IOException("The vault is already open in another window: " + file);
        }
        return new FileStorage(channel);
    }

    private static boolean isLocked(FileChannel channel) throws IOException {
        try {
            return channel.tryLock(LOCKED_BYTE, 1, false) != null;
        } catch (OverlappingFileLockException heldByThisApp) {
            return false;
        }
    }

    @Override
    public long size() throws IOException {
        return channel.size();
    }

    @Override
    public byte[] read(long position, int count) throws IOException {
        final ByteBuffer bytes = ByteBuffer.allocate(count);
        while (bytes.hasRemaining()) {
            if (channel.read(bytes, position + bytes.position()) < 0) {
                throw new EOFException("The file ends before byte " + (position + count));
            }
        }
        return bytes.array();
    }

    @Override
    public void write(long position, byte[] bytes) throws IOException {
        final ByteBuffer rest = ByteBuffer.wrap(bytes);
        while (rest.hasRemaining()) {
            channel.write(rest, position + rest.position());
        }
    }

    @Override
    public void flush() throws IOException {
        channel.force(false);
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }
}
