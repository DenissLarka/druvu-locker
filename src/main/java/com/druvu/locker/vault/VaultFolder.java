package com.druvu.locker.vault;

import java.util.UUID;

/**
 * A folder in the vault.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public record VaultFolder(UUID id, UUID folder, String name) implements Entry {

    public VaultFolder {
        name = Names.checked(name);
    }
}
