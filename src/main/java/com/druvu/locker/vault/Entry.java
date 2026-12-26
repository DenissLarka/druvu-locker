package com.druvu.locker.vault;

import java.util.UUID;

/**
 * A file or a folder in the vault. It never changes: a renamed file is a new entry with the same id.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public sealed interface Entry permits VaultFile, VaultFolder {

    UUID id();

    /** The id of the folder it is in. */
    UUID folder();

    String name();
}
