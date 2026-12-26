package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.Content;
import com.druvu.locker.sealedfile.SealedFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;

/**
 * One import: copies files and folders from the disk into a draft. The files' bytes go into the vault file right away;
 * they count once the draft is saved.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Import {

    private final SealedFile vaultFile;
    private final Path vaultLocation;
    private final IndexDraft draft;
    private final TakenName takenName;

    Import(SealedFile vaultFile, Path vaultLocation, IndexDraft draft, TakenName takenName) {
        this.vaultFile = vaultFile;
        this.vaultLocation = vaultLocation;
        this.draft = draft;
        this.takenName = takenName;
    }

    /** Copies a file, or a folder with everything in it. Links are left out. */
    void copy(Path source, VaultFolder target) throws IOException {
        final Path fileName = source.getFileName();
        if (fileName == null) {
            throw new IOException("A whole disk cannot be imported: " + source);
        }
        final String name = fileName.toString();
        final BasicFileAttributes attributes =
                Files.readAttributes(source, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (attributes.isDirectory()) {
            copyInside(source, folder(name, target));
        } else if (attributes.isRegularFile() && !isTheVaultItself(source)) {
            put(VaultFile.named(name, attributes.lastModifiedTime().toInstant(), store(source)), target);
        }
    }

    private void copyInside(Path directory, VaultFolder target) throws IOException {
        try (DirectoryStream<Path> inside = Files.newDirectoryStream(directory)) {
            for (Path source : inside) {
                copy(source, target);
            }
        }
    }

    /** The folder with this name, which is filled up when it is there already. */
    private VaultFolder folder(String name, VaultFolder target) throws IOException {
        final Optional<Entry> taken = draft.find(target, name);
        if (taken.isPresent() && taken.get() instanceof VaultFolder existing) {
            return existing;
        }
        final VaultFolder added = VaultFolder.named(draft.freeName(target, name));
        draft.add(target, added);
        return added;
    }

    private void put(VaultFile file, VaultFolder target) throws IOException {
        final Optional<Entry> taken = draft.find(target, file.name());
        if (takenName == TakenName.REPLACE && taken.isPresent() && taken.get() instanceof VaultFile existing) {
            draft.replace(existing.withContentOf(file));
        } else {
            draft.add(target, file.renamed(draft.freeName(target, file.name())));
        }
    }

    private Content store(Path source) throws IOException {
        try (InputStream bytes = Files.newInputStream(source)) {
            return vaultFile.store(bytes);
        }
    }

    /** It would grow while it is copied, without end. */
    private boolean isTheVaultItself(Path source) throws IOException {
        return Files.isSameFile(source, vaultLocation);
    }
}
