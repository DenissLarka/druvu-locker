package com.druvu.locker.vault;

/**
 * Follows a long copy into the vault or out of it, and can end it. The thread that copies calls it, never the FX
 * thread.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public interface CopyMonitor {

    /** @param fraction how much is copied, from 0 to 1 */
    void progress(double fraction);

    /**
     * Asked again and again while it copies. After a yes the copy fails with a {@link CopyCancelledException} and
     * leaves nothing behind. This is the only way to end one: interrupting its thread would close the vault's file.
     */
    boolean isCancelled();
}
