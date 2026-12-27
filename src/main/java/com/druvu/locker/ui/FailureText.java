package com.druvu.locker.ui;

import com.druvu.locker.sealedfile.VaultException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Says to the user why something failed. The exceptions of the JDK name a file and leave the reason to their type.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class FailureText {

    private FailureText() {}

    static String of(Throwable failure) {
        return switch (failure) {
            case VaultException refused -> refused.getMessage();
            case InvalidPathException refused ->
                refused.getReason() + (refused.getInput().isBlank() ? "" : ": " + refused.getInput());
            case FileSystemException told when told.getReason() != null -> told.getReason() + ": " + shown(told);
            case FileAlreadyExistsException taken -> "There is a file already: " + shown(taken);
            case NoSuchFileException missing -> missing(Path.of(missing.getFile()));
            case AccessDeniedException denied -> "No access to " + shown(denied);
            default ->
                failure.getMessage() == null
                        ? "Something went wrong: " + failure.getClass().getSimpleName()
                        : failure.getMessage();
        };
    }

    /** The folder, when that is what is missing: the file may be one that the user has never heard of. */
    private static String missing(Path file) {
        final Path folder = file.getParent();
        return folder == null || Files.isDirectory(folder)
                ? "There is no file " + HomePath.shown(file)
                : "There is no folder " + HomePath.shown(folder);
    }

    private static String shown(FileSystemException failure) {
        try {
            return HomePath.shown(Path.of(failure.getFile()));
        } catch (InvalidPathException onlyAName) { // of an entry in the vault, which this system could not write
            return failure.getFile();
        }
    }
}
