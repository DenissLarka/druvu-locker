package com.druvu.locker.vault;

/**
 * How much of the vault file is in use.
 *
 * @param size the size of the file in bytes
 * @param dead how much of it was left behind by deleted and replaced files, and would be freed by a clean-up
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public record Space(long size, long dead) {

    /** Below this, a clean-up frees too little to be worth its time. */
    private static final long WORTH_IT = 100L << 20;

    /** More than half of a file is dead, and that is not little. */
    boolean isCleanUpDue() {
        return dead > size / 2 && dead > WORTH_IT;
    }
}
