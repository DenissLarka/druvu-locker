package com.druvu.locker.sealedfile;

import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.Objects;

/**
 * A file on the disk, held by one app at a time.
 *
 * <p>A new file, or a rewritten one, is made beside its place under a hidden name and moved there when it is complete.
 * A crash can only leave the hidden file behind, which the next {@link #open} removes.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class FileStorage implements Storage {

    /** Far beyond any vault's end: Windows keeps other programs, such as a backup, from reading locked bytes. */
    private static final long LOCKED_BYTE = Long.MAX_VALUE - 1;

    private final Path file;
    private FileChannel channel;

    private FileStorage(Path file, FileChannel channel) {
        this.file = file;
        this.channel = channel;
    }

    /**
     * Makes a new file with what the filling writes.
     *
     * @throws FileAlreadyExistsException when there is a file already; it is left alone
     */
    static void create(Path file, Filling<?> filling) throws IOException {
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(file.toString());
        }
        fillBeside(file, filling, unfinished -> {
            Files.move(unfinished, file);
            flushFolder(file);
        });
    }

    static FileStorage open(Path file) throws IOException {
        final Path real = file.toRealPath(); // a rewrite must replace the file, not a link to it
        final FileStorage opened = new FileStorage(real, hold(real));
        Files.deleteIfExists(beside(real)); // nobody else can be writing it while this app holds the file
        return opened;
    }

    @Override
    public <T> T rewrite(Filling<T> filling) throws IOException {
        return fillBeside(file, filling, unfinished -> {
            copyPermissions(file, unfinished);
            channel.close(); // Windows does not replace an open file
            try {
                Files.move(unfinished, file, StandardCopyOption.ATOMIC_MOVE); // over the old one
            } catch (IOException notReplaced) {
                channel = hold(file);
                throw notReplaced;
            }
            // The new file is in place. If this fails, the channel stays closed: see Storage.rewrite.
            flushFolder(file);
            channel = hold(file);
        });
    }

    /** Fills a hidden file beside the given one, and lets it be placed when it is complete and on the disk. */
    private static <T> T fillBeside(Path file, Filling<T> filling, Placing placing) throws IOException {
        final Path unfinished = beside(file);
        final FileChannel channel =
                hold(unfinished, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        try {
            final T filled;
            try (FileStorage empty = new FileStorage(unfinished, channel)) {
                channel.truncate(0); // what a crash may have left
                filled = filling.fill(empty);
                empty.flush();
            }
            placing.place(unfinished);
            return filled;
        } finally {
            Files.deleteIfExists(unfinished);
        }
    }

    @FunctionalInterface
    private interface Placing {
        void place(Path unfinished) throws IOException;
    }

    private static void copyPermissions(Path from, Path to) throws IOException {
        final PosixFileAttributeView view = Files.getFileAttributeView(from, PosixFileAttributeView.class);
        if (view != null) { // not on Windows, where a file takes them from its folder
            Files.setPosixFilePermissions(to, view.readAttributes().permissions());
        }
    }

    private static Path beside(Path file) {
        return file.resolveSibling("." + file.getFileName() + ".new");
    }

    private static FileChannel hold(Path file) throws IOException {
        return hold(file, StandardOpenOption.READ, StandardOpenOption.WRITE);
    }

    private static FileChannel hold(Path file, StandardOpenOption... options) throws IOException {
        final FileChannel channel = FileChannel.open(file, options);
        if (!isLocked(channel)) {
            channel.close();
            throw new IOException("The vault is already open in another window: " + file);
        }
        return channel;
    }

    private static boolean isLocked(FileChannel channel) throws IOException {
        try {
            return channel.tryLock(LOCKED_BYTE, 1, false) != null;
        } catch (OverlappingFileLockException heldByThisApp) {
            return false;
        }
    }

    /** A moved file is safe from a power cut only when its folder is on the disk too. Windows sees to that itself. */
    private static void flushFolder(Path file) throws IOException {
        if (File.separatorChar == '/') {
            final Path folder = Objects.requireNonNull(file.toAbsolutePath().getParent(), "A file is in a folder");
            try (FileChannel names = FileChannel.open(folder, StandardOpenOption.READ)) {
                names.force(true);
            }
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
    public long append(byte[] bytes) throws IOException {
        final long end = channel.size();
        overwrite(end, bytes);
        return end;
    }

    @Override
    public void cutTo(long size) throws IOException {
        channel.truncate(size);
    }

    @Override
    public void overwrite(long position, byte[] bytes) throws IOException {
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
