package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.testng.annotations.Test;

/** Unit test for what the user reads when something fails. */
public class FailureTextTest {

    private static final Path FILE = HomePath.of("my.locker");

    @Test
    public void aFileIsNamedWithTheReason() {
        assertThat(FailureText.of(new FileAlreadyExistsException(FILE.toString())))
                .isEqualTo("There is a file already: " + HomePath.shown(FILE));
        assertThat(FailureText.of(new AccessDeniedException(FILE.toString())))
                .isEqualTo("No access to " + HomePath.shown(FILE));
        assertThat(FailureText.of(new FileSystemException(FILE.toString(), null, "No space left on device")))
                .isEqualTo("No space left on device: " + HomePath.shown(FILE));
    }

    @Test
    public void aMissingFolderIsNamedInsteadOfTheFileInIt() {
        final Path folder = HomePath.of("no such folder");

        assertThat(FailureText.of(new NoSuchFileException(FILE.toString())))
                .isEqualTo("There is no file " + HomePath.shown(FILE));
        assertThat(FailureText.of(
                        new NoSuchFileException(folder.resolve(".hidden").toString())))
                .isEqualTo("There is no folder " + HomePath.shown(folder));
    }

    @Test
    public void theReasonThatTheVaultGivesIsTold() {
        final String reason = "The name is taken in this folder";

        assertThat(FailureText.of(new FileAlreadyExistsException("notes.md", null, reason)))
                .isEqualTo(reason + ": notes.md");
        assertThat(FailureText.of(new FileAlreadyExistsException("no path \u0000", null, reason)))
                .isEqualTo(reason + ": no path \u0000");
    }

    @Test
    public void aMessageForTheUserIsKept() {
        assertThat(FailureText.of(new InvalidPathException("a/b", "A name cannot contain /")))
                .isEqualTo("A name cannot contain /: a/b");
        assertThat(FailureText.of(new InvalidPathException(" ", "A name cannot be empty")))
                .isEqualTo("A name cannot be empty");
        assertThat(FailureText.of(new IOException("The disk is gone"))).isEqualTo("The disk is gone");
        assertThat(FailureText.of(new IllegalStateException()))
                .isEqualTo("Something went wrong: IllegalStateException");
    }
}
