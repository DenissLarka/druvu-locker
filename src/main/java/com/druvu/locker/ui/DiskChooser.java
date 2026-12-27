package com.druvu.locker.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * The system's dialogs for choosing files and folders. The answer is empty when the user gives up.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class DiskChooser {

    static final String VAULT_ENDING = ".locker";

    private DiskChooser() {}

    static Optional<Path> existingVault(Window owner) {
        return path(vaults("Open a vault").showOpenDialog(owner));
    }

    /** @param offered where the dialog starts, and the name it offers */
    static Optional<Path> newVault(Window owner, Path offered) {
        final FileChooser chooser = vaults("New vault");
        chooser.setInitialFileName(String.valueOf(offered.getFileName()));
        final Path folder = offered.getParent();
        if (folder != null && Files.isDirectory(folder)) {
            chooser.setInitialDirectory(folder.toFile());
        }
        return path(chooser.showSaveDialog(owner));
    }

    static Optional<List<Path>> files(Window owner, String title) {
        final FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        return Optional.ofNullable(chooser.showOpenMultipleDialog(owner))
                .map(files -> files.stream().map(File::toPath).toList());
    }

    static Optional<Path> folder(Window owner, String title) {
        final DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        return path(chooser.showDialog(owner));
    }

    private static FileChooser vaults(String title) {
        final FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Vaults", "*" + VAULT_ENDING));
        return chooser;
    }

    private static Optional<Path> path(File chosen) {
        return Optional.ofNullable(chosen).map(File::toPath);
    }
}
