package com.druvu.locker.vault;

import java.time.Instant;
import java.util.UUID;

/**
 * A file in the vault.
 *
 * @param added when it came into the vault
 * @param changed when its content was last changed, before it came into the vault
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public record VaultFile(UUID id, UUID folder, String name, Instant added, Instant changed, Content content)
        implements Entry {

    public VaultFile {
        name = Names.checked(name);
    }

    public long size() {
        return content.size();
    }
}
