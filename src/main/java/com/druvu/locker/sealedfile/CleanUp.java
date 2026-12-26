package com.druvu.locker.sealedfile;

import java.io.IOException;

/**
 * Says what stays in a {@link SealedFile} when it is {@linkplain SealedFile#cleanUp cleaned up}.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
@FunctionalInterface
public interface CleanUp {

    /**
     * Copies every content that stays, and returns the index that names the copies.
     *
     * @param copier copies one content and returns the copy
     */
    byte[] keep(Copier copier) throws IOException;

    /** Copies a content into the new file. */
    @FunctionalInterface
    interface Copier {
        Content copy(Content content) throws IOException;
    }
}
