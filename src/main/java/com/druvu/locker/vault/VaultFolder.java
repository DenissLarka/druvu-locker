package com.druvu.locker.vault;

import java.util.UUID;

/**
 * A folder in the vault.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public record VaultFolder(UUID id, String name) implements Entry {

    public VaultFolder {
        name = Names.checked(name);
    }

    static VaultFolder named(String name) {
        return new VaultFolder(UUID.randomUUID(), name);
    }

    @Override
    public VaultFolder renamed(String newName) {
        return new VaultFolder(id, newName);
    }
}
