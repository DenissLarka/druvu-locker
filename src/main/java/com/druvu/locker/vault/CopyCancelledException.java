package com.druvu.locker.vault;

import java.io.IOException;

/**
 * The user ended a copy. Nothing of it is in the vault or on the disk.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public final class CopyCancelledException extends IOException {

    CopyCancelledException() {
        super("Cancelled");
    }
}
