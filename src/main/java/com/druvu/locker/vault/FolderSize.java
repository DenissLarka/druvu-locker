package com.druvu.locker.vault;

/**
 * How much is in a folder, with everything below it.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record FolderSize(int files, long bytes) {

    public static final FolderSize EMPTY = new FolderSize(0, 0);

    FolderSize plus(FolderSize other) {
        return new FolderSize(files + other.files, bytes + other.bytes);
    }
}
