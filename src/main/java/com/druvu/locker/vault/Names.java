package com.druvu.locker.vault;

import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * What a file or a folder in the vault may be called: a name that Windows, macOS and Linux can all write. So every
 * export comes out whole, on whatever system, and no name leads it out of the folder it writes to.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Names {

    /** Linux takes no more; the others count characters, and so take at least as many. */
    private static final int MAX_BYTES = 255;

    private static final String FORBIDDEN = "/\\:*?\"<>|";

    /** Devices to Windows, with any ending: what is written to a file "nul.txt" is gone. */
    private static final Pattern DEVICE = Pattern.compile(
            "(con|prn|aux|nul|conin\\$|conout\\$|(com|lpt)[0-9\u00b9\u00b2\u00b3])\\s*(\\..*)?",
            Pattern.CASE_INSENSITIVE);

    private Names() {}

    /**
     * Returns the name, with accented letters in their one-character form.
     *
     * @throws InvalidPathException when not every system can write the name; its reason is written for the user
     */
    static String checked(String typed) {
        final String name = Normalizer.normalize(typed, Normalizer.Form.NFC);
        if (!name.equals(usable(name))) {
            throw new InvalidPathException(name, whatIsWrongWith(name));
        }
        return name;
    }

    private static String whatIsWrongWith(String name) {
        if (name.isBlank()) {
            return "A name cannot be empty";
        }
        if (name.codePoints().anyMatch(Names::isForbidden)) {
            return "A name cannot contain / \\ : * ? \" < > | or invisible characters";
        }
        if (!name.equals(withoutLooseEnds(name))) {
            return "A name cannot start or end with a space, or end with a dot";
        }
        return DEVICE.matcher(name).matches() ? "Windows keeps this name for itself" : "This name is too long";
    }

    /**
     * Makes a name that {@link #checked} accepts out of any other, and leaves a good one as it is. For names that
     * nobody can be asked about: those of files on a disk, where each system allows some that the others do not.
     */
    static String usable(String name) {
        final StringBuilder replaced = new StringBuilder();
        name.codePoints().map(c -> isForbidden(c) ? '_' : c).forEach(replaced::appendCodePoint);
        String usable = withoutLooseEnds(Normalizer.normalize(replaced, Normalizer.Form.NFC));
        if (DEVICE.matcher(usable).matches()) {
            final int endOfDevice = usable.indexOf('.') < 0 ? usable.length() : usable.indexOf('.');
            usable = usable.substring(0, endOfDevice).strip() + "_" + usable.substring(endOfDevice);
        }
        if (bytesOf(usable) > MAX_BYTES) {
            final FileName parts = FileName.of(usable);
            usable = withoutLooseEnds(shortened(parts.stem(), parts.ending()));
        }
        return usable.isEmpty() ? "_" : usable;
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

    /** Whether the file has this name, whichever of its two forms the disk uses for an accented letter. */
    static boolean isWritten(Path file, String name) {
        return Normalizer.normalize(String.valueOf(file.getFileName()), Normalizer.Form.NFC)
                .equals(name);
    }

    /** "report (2).pdf" for "report.pdf" and 2. */
    static String numbered(String name, int number) {
        final FileName parts = FileName.of(name);
        return shortened(parts.stem(), " (" + number + ")" + parts.ending());
    }

    private static boolean isForbidden(int character) {
        return FORBIDDEN.indexOf(character) >= 0
                || Character.isISOControl(character)
                || Character.getType(character) == Character.SURROGATE // half of a pair, which UTF-8 cannot write
                || Character.getType(character)
                        == Character.UNASSIGNED; // macOS writes none that Unicode has not given out
    }

    /** Windows drops spaces and dots at the end without a word. A space at the start is only ever a slip. */
    private static String withoutLooseEnds(String name) {
        String rest = name.strip();
        while (rest.endsWith(".")) {
            rest = rest.substring(0, rest.length() - 1).strip();
        }
        return rest;
    }

    /** Both parts together, the first one cut where the name would get too long. */
    private static String shortened(String stem, String rest) {
        final int room = MAX_BYTES - bytesOf(rest);
        int end = 0;
        int bytes = 0;
        while (end < stem.length()) {
            final String character = Character.toString(stem.codePointAt(end));
            bytes += bytesOf(character);
            if (bytes > room) {
                break;
            }
            end += character.length();
        }
        return stem.substring(0, end) + rest;
    }

    private static int bytesOf(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }
}
