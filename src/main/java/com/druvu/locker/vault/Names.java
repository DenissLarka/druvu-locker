package com.druvu.locker.vault;

import java.nio.file.InvalidPathException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * What a file or a folder may be called: a name must not lead an export out of the folder it writes to.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Names {

    private static final int MAX_LENGTH = 255;

    private Names() {}

    /**
     * Returns the name, with accented letters in their one-character form.
     *
     * @throws InvalidPathException when no file could have this name; its reason is written for the user
     */
    static String checked(String typed) {
        final String name = Normalizer.normalize(typed, Normalizer.Form.NFC);
        if (name.isBlank()) {
            throw new InvalidPathException(name, "A name cannot be empty");
        }
        if (name.length() > MAX_LENGTH) { // counted after normalising, which can make a name longer
            throw new InvalidPathException(name, "A name cannot be longer than " + MAX_LENGTH + " characters");
        }
        if (isPlaceOnTheDisk(name)) {
            throw new InvalidPathException(name, "This name has a meaning of its own");
        }
        if (name.codePoints().anyMatch(Names::isForbidden)) {
            throw new InvalidPathException(name, "A name cannot contain /, \\ or control characters");
        }
        return name;
    }

    /**
     * Makes a name that {@link #checked} accepts out of any other, and leaves a good one as it is. For names that
     * nobody can be asked about: macOS and Linux allow characters that no other system can write, and macOS itself
     * makes such a file for the icon of a folder.
     */
    static String usable(String name) {
        final StringBuilder replaced = new StringBuilder();
        name.codePoints().map(c -> isForbidden(c) ? '_' : c).forEach(replaced::appendCodePoint);
        final String usable = cut(Normalizer.normalize(replaced, Normalizer.Form.NFC), MAX_LENGTH);
        return usable.isBlank() || isPlaceOnTheDisk(usable) ? "_" : usable;
    }

    /**
     * Two names with the same key cannot be in one folder: macOS and Windows take them for one file. Upper and lower
     * case are the same in it, and so are the two forms that Unicode has for an accented letter.
     */
    static String key(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    /** The name itself, or the first free one of "name (2)", "name (3)" and so on. */
    static String free(String name, Predicate<String> isTaken) {
        String free = name;
        for (int number = 2; isTaken.test(free); number++) {
            free = numbered(name, number);
        }
        return free;
    }

    /** "report (2).pdf" for "report.pdf" and 2. */
    static String numbered(String name, int number) {
        final FileName parts = FileName.of(name);
        final String numberAndEnding = " (" + number + ")" + parts.ending();
        return cut(parts.stem(), MAX_LENGTH - numberAndEnding.length()) + numberAndEnding;
    }

    private static boolean isPlaceOnTheDisk(String name) {
        return ".".equals(name) || "..".equals(name);
    }

    private static boolean isForbidden(int character) {
        return character == '/'
                || character == '\\'
                || Character.isISOControl(character)
                || Character.getType(character) == Character.SURROGATE; // half of a pair, which UTF-8 cannot write
    }

    /** The start of the name, without half a character at its end. */
    private static String cut(String name, int length) {
        if (name.length() <= length) {
            return name;
        }
        final int end = Math.max(length, 0);
        return name.substring(0, end > 0 && Character.isHighSurrogate(name.charAt(end - 1)) ? end - 1 : end);
    }
}
