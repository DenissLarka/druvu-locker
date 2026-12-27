package com.druvu.locker.ui;

import com.druvu.locker.ui.RunningCopy.Direction;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.ExportPlan;
import com.druvu.locker.vault.IfTaken;
import com.druvu.locker.vault.ImportPlan;
import com.druvu.locker.vault.Vault;
import com.druvu.locker.vault.VaultFolder;
import java.nio.file.Path;
import java.util.List;

/**
 * Copies files into the vault and out of it. Each way takes the same steps: the user chooses, the copy looks where it
 * goes, the user decides about taken names, the copy runs.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultCopies {

    private final Vault vault;
    private final VaultWork work;
    private final Messages messages;
    private final VaultTree tree;

    VaultCopies(Vault vault, VaultWork work, Messages messages, VaultTree tree) {
        this.vault = vault;
        this.work = work;
        this.messages = messages;
        this.tree = tree;
    }

    /** Imports files that the user chooses, into the selected folder. */
    void importFiles() {
        final VaultFolder folder = tree.selectedFolder();
        DiskChooser.files(messages.window(), importTitle(folder)).ifPresent(chosen -> importInto(folder, chosen));
    }

    /** Imports a folder that the user chooses, into the selected one. */
    void importFolder() {
        final VaultFolder folder = tree.selectedFolder();
        DiskChooser.folder(messages.window(), importTitle(folder))
                .ifPresent(chosen -> importInto(folder, List.of(chosen)));
    }

    /** Imports files and folders that were chosen or dropped. */
    void importInto(VaultFolder folder, List<Path> sources) {
        work.run("prepare the import", () -> vault.planImport(folder, sources), plan -> {
            if (plan.files() == 0) {
                messages.tell("There is nothing to import. Links and the vault itself are left out.");
            } else {
                new TakenNames(plan.files(), plan.takenNames(), true)
                        .decide(importTitle(folder), messages)
                        .ifPresent(decided -> importAll(plan, decided));
            }
        });
    }

    /** Exports the selected entry to where the user chooses. */
    void export() {
        tree.selected()
                .ifPresent(entry -> DiskChooser.folder(messages.window(), exportTitle(entry))
                        .ifPresent(directory -> exportTo(directory, entry)));
    }

    /** Exports a file or a folder into the folder that was chosen. */
    void exportTo(Path directory, Entry entry) {
        work.run(
                "prepare the export",
                () -> vault.planExport(entry, directory),
                plan -> new TakenNames(1, plan.takenNames(), plan.canReplace())
                        .decide(exportTitle(entry), messages)
                        .ifPresent(decided -> export(plan, decided)));
    }

    private void importAll(ImportPlan plan, IfTaken decided) {
        final List<Path> sources = plan.sources();
        final String name =
                sources.size() == 1 ? String.valueOf(sources.getFirst().getFileName()) : Wording.files(plan.files());
        work.copy(
                Direction.IMPORT,
                name,
                monitor -> {
                    vault.importAll(plan, decided, monitor);
                    return plan;
                },
                imported -> {
                    tree.refresh();
                    tellChangedNames(imported.changedNames());
                });
    }

    private void tellChangedNames(List<String> names) {
        if (!names.isEmpty()) {
            messages.tell("So that every system can write them, " + Wording.names(names.size()) + " changed, as in "
                    + names.getFirst() + ".");
        }
    }

    private void export(ExportPlan plan, IfTaken decided) {
        work.copy(
                Direction.EXPORT,
                plan.entry().name(),
                monitor -> vault.export(plan, decided, monitor),
                exported -> messages.tell("Exported to " + HomePath.shown(exported)));
    }

    private String importTitle(VaultFolder folder) {
        return "Import into " + (folder.equals(vault.root()) ? "the vault" : folder.name());
    }

    private static String exportTitle(Entry entry) {
        return "Export " + entry.name();
    }
}
