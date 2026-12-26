package com.druvu.locker.vault;

import java.util.UUID;

/**
 * A file or a folder in the vault, as it was when it was read. A renamed file is a new entry with the same id. Where an
 * entry is, is not a part of it: the vault knows which folder holds what.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public sealed interface Entry permits VaultFile, VaultFolder {

    /** Stays the same for as long as the entry is in the vault. */
    UUID id();

    String name();

    /** The same entry under another name. */
    Entry renamed(String newName);
}
