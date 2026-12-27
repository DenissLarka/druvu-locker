package com.druvu.locker.vault;

/**
 * A name in two parts: "report" and ".pdf". A name that only starts with a dot has no ending.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record FileName(String stem, String ending) {

    public static FileName of(String name) {
        final int dot = name.lastIndexOf('.');
        return dot > 0 ? new FileName(name.substring(0, dot), name.substring(dot)) : new FileName(name, "");
    }
}
