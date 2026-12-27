package com.druvu.locker.vault;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Goes through what an import brings in: files, and folders with everything in them. Links are left out, and so is the
 * vault's own file, which would grow while it is copied, without end.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class DiskWalk {

    /** @param <F> what stands for a folder of the vault */
    interface Visitor<F> {

        /** @return the folder that takes what is inside this one */
        F folder(Path source, String name, F parent) throws IOException;

        void file(Path source, String name, BasicFileAttributes attributes, F parent) throws IOException;
    }

    private final Path vaultLocation;

    DiskWalk(Path vaultLocation) {
        this.vaultLocation = vaultLocation;
    }

    <F> void walk(Path source, F parent, Visitor<F> visitor) throws IOException {
        final Path fileName = source.getFileName();
        if (fileName == null) {
            throw new IOException("A whole disk cannot be imported: " + source);
        }
        final String name = Names.usable(fileName.toString());
        final BasicFileAttributes attributes =
                Files.readAttributes(source, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (attributes.isDirectory()) {
            walkInside(source, visitor.folder(source, name, parent), visitor);
        } else if (attributes.isRegularFile() && !Files.isSameFile(source, vaultLocation)) {
            visitor.file(source, name, attributes, parent);
        }
    }

    private <F> void walkInside(Path directory, F folder, Visitor<F> visitor) throws IOException {
        try (DirectoryStream<Path> inside = Files.newDirectoryStream(directory)) {
            for (Path source : inside) {
                walk(source, folder, visitor);
            }
        }
    }
}
