package com.druvu.locker.vault;

/** What an import does with a file whose name is taken in its folder. */
public enum TakenName {
    /** The new content takes the place of the old one. */
    REPLACE,
    /** The new file gets a number: "report (2).pdf". */
    KEEP_BOTH
}
