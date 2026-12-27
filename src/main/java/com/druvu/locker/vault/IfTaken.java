package com.druvu.locker.vault;

/**
 * What a copy does with a file whose name is taken where it goes.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public enum IfTaken {
    /** The new content takes the place of the old one. */
    REPLACE,
    /** The new file gets a number: "report (2).pdf". */
    KEEP_BOTH
}
