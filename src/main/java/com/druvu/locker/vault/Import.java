package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.Content;
import com.druvu.locker.sealedfile.SealedFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * One import: copies files and folders from the disk into a draft. The files' bytes go into the vault file right away;
 * they count once the draft is saved.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Import implements DiskWalk.Visitor<VaultFolder> {

    private final SealedFile vaultFile;
    private final IndexDraft draft;
    private final IfTaken ifTaken;
    private final CopyProgress progress;
    /** What came in so far. Nobody was asked whether files that come in together may replace each other. */
    private final Set<UUID> broughtIn = new HashSet<>();

    Import(SealedFile vaultFile, IndexDraft draft, IfTaken ifTaken, CopyProgress progress) {
        this.vaultFile = vaultFile;
        this.draft = draft;
        this.ifTaken = ifTaken;
        this.progress = progress;
    }

    /** The folder with this name, which is filled up when it is there already. */
    @Override
    public VaultFolder folder(Path source, String name, VaultFolder parent) throws IOException {
        final Optional<Entry> taken = draft.find(parent, name);
        if (taken.isPresent() && taken.get() instanceof VaultFolder existing) {
            return existing;
        }
        final VaultFolder added = VaultFolder.named(draft.freeName(parent, name));
        draft.add(parent, added);
        return added;
    }

    @Override
    public void file(Path source, String name, BasicFileAttributes attributes, VaultFolder parent) throws IOException {
        progress.checkCancelled();
        put(VaultFile.named(name, attributes.lastModifiedTime().toInstant(), store(source)), parent);
    }

    private void put(VaultFile file, VaultFolder parent) throws IOException {
        final Optional<Entry> taken = draft.find(parent, file.name());
        if (ifTaken == IfTaken.REPLACE
                && taken.isPresent()
                && taken.get() instanceof VaultFile existing
                && broughtIn.add(existing.id())) {
            draft.replace(existing.withContentOf(file));
        } else {
            draft.add(parent, file.renamed(draft.freeName(parent, file.name())));
            broughtIn.add(file.id());
        }
    }

    private Content store(Path source) throws IOException {
        try (InputStream bytes = progress.counted(Files.newInputStream(source))) {
            return vaultFile.store(bytes);
        }
    }
}
