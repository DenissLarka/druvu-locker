package com.druvu.locker.ui;

import com.druvu.locker.vault.FolderSize;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Sizes, counts and dates as the user reads them. In English, like the rest of the app, whatever the computer speaks.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class Wording {

    private static final Locale LANGUAGE = Locale.ENGLISH;
    private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", LANGUAGE);
    private static final String[] UNITS = {"KB", "MB", "GB", "TB"};
    /** The step from one unit to the next, as Finder and the makers of disks count. */
    private static final double STEP = 1000;

    private Wording() {}

    /** "1 name was", "3 names were". */
    static String names(int count) {
        return count == 1 ? "1 name was" : String.format(LANGUAGE, "%,d names were", count);
    }

    /** "1 file", "10,000 files". */
    static String files(int count) {
        return count == 1 ? "1 file" : String.format(LANGUAGE, "%,d files", count);
    }

    /** "999 bytes", "2.4 MB". */
    static String size(long bytes) {
        if (bytes < STEP) {
            return bytes == 1 ? "1 byte" : bytes + " bytes";
        }
        double amount = bytes / STEP;
        int unit = 0;
        while (rounded(amount) >= STEP && unit < UNITS.length - 1) { // 999,999 bytes are 1 MB, not 1000 KB
            amount /= STEP;
            unit++;
        }
        return new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(LANGUAGE)).format(rounded(amount)) + " "
                + UNITS[unit];
    }

    /** "214 files, 1.3 GB". */
    static String size(FolderSize folder) {
        return files(folder.files()) + ", " + size(folder.bytes());
    }

    /** "12 Nov 2026, 14:08", in the computer's time zone. */
    static String moment(Instant moment) {
        return MOMENT.format(moment.atZone(ZoneId.systemDefault()));
    }

    private static double rounded(double amount) {
        return Math.round(amount * 10) / 10.0;
    }
}
