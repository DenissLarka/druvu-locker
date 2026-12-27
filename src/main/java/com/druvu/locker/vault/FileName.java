package com.druvu.locker.vault;

/**
 * A name in two parts: "report" and ".pdf". A name that only starts with a dot has no ending, and nor has one where a
 * whole sentence follows the last dot.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record FileName(String stem, String ending) {

    private static final int LONGEST_ENDING = 20;

    public static FileName of(String name) {
        final int dot = name.lastIndexOf('.');
        final boolean isEnding = dot > 0 && name.length() - dot <= LONGEST_ENDING && name.indexOf(' ', dot) < 0;
        return isEnding ? new FileName(name.substring(0, dot), name.substring(dot)) : new FileName(name, "");
    }
}
