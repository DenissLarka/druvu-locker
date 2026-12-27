package com.druvu.locker;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.locker.sealedfile.WrongPasswordException;
import java.util.Arrays;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Keeps the names of files out of the log. The executor logs what failed with its title and its exception, and both
 * name files: what is encrypted in the vault would be readable beside it.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class LogPrivacy {

    /** Held here, as the JDK forgets a logger that nobody holds, and its filter with it. */
    private static final Logger EXECUTOR = Logger.getLogger(FxExec.class.getName());

    private LogPrivacy() {}

    static void setUp() {
        EXECUTOR.setFilter(entry -> {
            final boolean isTypingError = entry.getThrown() instanceof WrongPasswordException;
            withoutNames(entry);
            return !isTypingError;
        });
    }

    private static void withoutNames(LogRecord entry) {
        final Throwable failure = entry.getThrown();
        entry.setThrown(null);
        entry.setMessage(failure == null ? "Something failed" : "Work in the background failed:" + trace(failure));
    }

    /** What failed and where, without the messages. */
    private static String trace(Throwable failure) {
        final String places = Arrays.stream(failure.getStackTrace())
                .map(place -> "\n\tat " + place)
                .collect(Collectors.joining());
        final Throwable cause = failure.getCause();
        return "\n" + failure.getClass().getName() + places + (cause == null ? "" : trace(cause));
    }
}
