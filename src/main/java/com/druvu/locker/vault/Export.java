package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.SealedFile;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.List;

/**
 * One export: copies a file, or a folder with everything in it, from the vault to the disk. It is made in a temporary
 * folder beside its target and moved there when it is complete, so a half one is never seen under its name.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Export {

    /** Not hidden: the user finds what is left when the app is stopped by force. */
    private static final String UNFINISHED = "unfinished-export-";

    private final SealedFile vaultFile;
    private final Path vaultLocation;
    private final Index index;
    private final CopyProgress progress;

    Export(SealedFile vaultFile, Path vaultLocation, Index index, CopyProgress progress) {
        this.vaultFile = vaultFile;
        this.vaultLocation = vaultLocation;
        this.index = index;
        this.progress = progress;
    }

    /** Looks at what is there already, and copies nothing. */
    static ExportPlan plan(Entry entry, Path directory, Path vaultLocation) throws IOException {
        final Path target = directory.resolve(entry.name());
        final List<TakenName> takenNames =
                isThere(target) ? List.of(new TakenName(entry.name(), freeName(directory, entry.name()))) : List.of();
        return new ExportPlan(entry, directory, takenNames, canReplace(entry, target, vaultLocation));
    }

    Path copy(Entry entry, Path directory, IfTaken ifTaken) throws IOException {
        final Path unfinished = Files.createTempDirectory(directory, UNFINISHED);
        try {
            final Path complete = write(entry, unfinished);
            return ifTaken == IfTaken.REPLACE
                    ? replace(complete, entry, directory.resolve(entry.name()))
                    : Files.move(complete, directory.resolve(freeName(directory, entry.name())));
        } finally {
            delete(unfinished);
        }
    }

    private Path replace(Path complete, Entry entry, Path target) throws IOException {
        if (isThere(target) && !canReplace(entry, target, vaultLocation)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        return Files.move(complete, target, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * Only a file takes the place of a file: a folder may hold files which nobody was asked about. And never that of
     * the open vault, whose name a backup of it has that is kept in it.
     */
    private static boolean canReplace(Entry entry, Path target, Path vaultLocation) throws IOException {
        return entry instanceof VaultFile
                && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
                && !Files.isSameFile(target, vaultLocation);
    }

    private static String freeName(Path directory, String name) {
        return Names.free(name, each -> isThere(directory.resolve(each)));
    }

    /** A link counts too, wherever it leads to. */
    private static boolean isThere(Path target) {
        return Files.exists(target, LinkOption.NOFOLLOW_LINKS);
    }

    private Path write(Entry entry, Path directory) throws IOException {
        // Two names in the vault can be one for the disk.
        final Path target = directory.resolve(freeName(directory, entry.name()));
        switch (entry) {
            case VaultFolder folder -> {
                Files.createDirectory(target);
                for (Entry inside : index.inside(folder)) {
                    write(inside, target);
                }
            }
            case VaultFile file -> {
                progress.checkCancelled();
                try (OutputStream bytes =
                        progress.counted(Files.newOutputStream(target, StandardOpenOption.CREATE_NEW))) {
                    vaultFile.load(file.content(), bytes);
                }
                Files.setLastModifiedTime(target, FileTime.from(file.changed()));
            }
        }
        return target;
    }

    private static void delete(Path path) throws IOException {
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            try (DirectoryStream<Path> inside = Files.newDirectoryStream(path)) {
                for (Path child : inside) {
                    delete(child);
                }
            }
        }
        Files.delete(path);
    }
}
