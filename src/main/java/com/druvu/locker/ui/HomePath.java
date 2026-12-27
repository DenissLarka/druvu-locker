package com.druvu.locker.ui;

import java.io.File;
import java.nio.file.Path;

/**
 * A path as the user reads and types it: "~" stands for the home folder.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class HomePath {

    private static final Path HOME = Path.of(System.getProperty("user.home"));
    private static final String SHORT = "~";

    private HomePath() {}

    /** A file in the home folder. */
    static Path of(String name) {
        return HOME.resolve(name);
    }

    static String shown(Path path) {
        return path.startsWith(HOME) ? SHORT + File.separator + HOME.relativize(path) : path.toString();
    }

    /**
     * What was typed, as a full path. A path that does not say where it starts, starts in the home folder.
     *
     * @throws java.nio.file.InvalidPathException when no file could have this path
     */
    static Path parse(String typed) {
        final String path = typed.strip();
        final boolean isShort = path.startsWith(SHORT + "/") || path.startsWith(SHORT + File.separator);
        return HOME.resolve(isShort ? path.substring(2) : path).normalize();
    }
}
