package com.druvu.locker.vault;

import java.nio.file.InvalidPathException;
import java.text.Normalizer;
import java.util.Locale;

/** What a file or a folder may be called: a name must not lead an export out of the folder it writes to. */
final class Names {

    private static final int MAX_LENGTH = 255;

    private Names() {}

    /**
     * Returns the name, with accented letters in their one-character form.
     *
     * @throws InvalidPathException when no file could have this name; its reason is written for the user
     */
    static String checked(String name) {
        if (name.isBlank()) {
            throw new InvalidPathException(name, "A name cannot be empty");
        }
        if (name.length() > MAX_LENGTH) {
            throw new InvalidPathException(name, "A name cannot be longer than " + MAX_LENGTH + " characters");
        }
        if (".".equals(name) || "..".equals(name)) {
            throw new InvalidPathException(name, "This name has a meaning of its own");
        }
        if (name.chars().anyMatch(c -> c == '/' || c == '\\' || Character.isISOControl(c))) {
            throw new InvalidPathException(name, "A name cannot contain /, \\ or control characters");
        }
        return Normalizer.normalize(name, Normalizer.Form.NFC);
    }

    /** Two names with the same key cannot be in one folder: macOS and Windows take them for one file. */
    static String key(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    /** "report (2).pdf" for "report.pdf" and 2. */
    static String numbered(String name, int number) {
        final int dot = name.lastIndexOf('.');
        final int end = dot > 0 ? dot : name.length();
        return name.substring(0, end) + " (" + number + ")" + name.substring(end);
    }
}
