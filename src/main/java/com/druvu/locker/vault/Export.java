package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.SealedFile;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;

/**
 * One export: copies a file, or a folder with everything in it, from the vault to the disk. It is made in a temporary
 * folder beside its target and moved there when it is complete, so a half one is never seen under its name.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Export {

    private final SealedFile vaultFile;
    private final Index index;

    Export(SealedFile vaultFile, Index index) {
        this.vaultFile = vaultFile;
        this.index = index;
    }

    Path copy(Entry entry, Path directory) throws IOException {
        final Path target = directory.resolve(entry.name());
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        final Path unfinished = Files.createTempDirectory(directory, ".locker-export-");
        try {
            return Files.move(write(entry, unfinished), target);
        } finally {
            delete(unfinished);
        }
    }

    private Path write(Entry entry, Path directory) throws IOException {
        final Path target = directory.resolve(entry.name());
        switch (entry) {
            case VaultFolder folder -> {
                Files.createDirectory(target);
                for (Entry inside : index.inside(folder)) {
                    write(inside, target);
                }
            }
            case VaultFile file -> {
                try (OutputStream bytes = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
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
