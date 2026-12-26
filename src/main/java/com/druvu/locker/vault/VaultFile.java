package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.Content;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * A file in the vault.
 *
 * @param added when its content came into the vault
 * @param changed when its content was last changed on the disk it came from
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public record VaultFile(UUID id, String name, Instant added, Instant changed, Content content) implements Entry {

    public VaultFile {
        name = Names.checked(name);
        // As exact as the vault keeps them, so that a file is equal to itself after a reopen.
        added = added.truncatedTo(ChronoUnit.MILLIS);
        changed = changed.truncatedTo(ChronoUnit.MILLIS);
    }

    static VaultFile named(String name, Instant changed, Content content) {
        return new VaultFile(UUID.randomUUID(), name, Instant.now(), changed, content);
    }

    public long size() {
        return content.size();
    }

    @Override
    public VaultFile renamed(String newName) {
        return new VaultFile(id, newName, added, changed, content);
    }

    /** The same file, its content at another place in the vault. */
    VaultFile withContent(Content moved) {
        return new VaultFile(id, name, added, changed, moved);
    }

    /** The same file with the content of another one. */
    VaultFile withContentOf(VaultFile other) {
        return new VaultFile(id, name, other.added, other.changed, other.content);
    }
}
