package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.FileName;
import com.druvu.locker.vault.FolderSize;
import com.druvu.locker.vault.Vault;
import com.druvu.locker.vault.VaultFile;
import com.druvu.locker.vault.VaultFolder;

/**
 * What the user can do with the vault besides copying ({@link VaultCopies}): asks what has to be asked, and starts the
 * work.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class VaultActions {

    private final Vault vault;
    private final FxExec exec;
    private final VaultWork work;
    private final Messages messages;
    private final VaultTree tree;

    VaultActions(Vault vault, FxExec exec, VaultWork work, Messages messages, VaultTree tree) {
        this.vault = vault;
        this.exec = exec;
        this.work = work;
        this.messages = messages;
        this.tree = tree;
    }

    void addFolder() {
        final VaultFolder folder = tree.selectedFolder();
        final String place = folder.equals(vault.root()) ? "" : " in " + folder.name();
        new NameDialog(exec, messages.window(), "New folder" + place)
                .show("Create", "Creating...", "add a folder", name -> vault.addFolder(folder, name), tree::refresh);
    }

    void rename() {
        tree.selected().ifPresent(entry -> {
            final String now = entry.name();
            // The ending of a file says what it is, so it is not what the user wants to type anew.
            final String firstPart =
                    entry instanceof VaultFile ? FileName.of(now).stem() : now;
            new NameDialog(exec, messages.window(), "Rename")
                    .offering(now, firstPart)
                    .show("Rename", "Renaming...", "rename " + now, name -> vault.rename(entry, name), tree::refresh);
        });
    }

    void delete() {
        tree.selected().ifPresent(entry -> {
            final Question<Boolean> question = new Question<Boolean>("Delete", "Delete " + entry.name() + "?", "Cancel")
                    .explained(loss(entry))
                    .dangerousAnswer("Delete", true);
            if (messages.ask(question).isPresent()) {
                work.run("delete " + entry.name(), () -> vault.delete(entry), tree::refresh);
            }
        });
    }

    void move(Entry entry, VaultFolder folder) {
        work.run("move " + entry.name(), () -> vault.move(entry, folder), tree::refresh);
    }

    void changePassword() {
        ChangePasswordDialog.show(
                messages.window(), exec, vault, () -> messages.tell("The vault has its new password."));
    }

    /** Frees the room that deleted and replaced files still take in the vault file. */
    void compact() {
        work.run(
                "compact the vault",
                () -> {
                    final long dead = vault.space().dead();
                    vault.cleanUp();
                    return dead;
                },
                freed -> messages.tell("The vault is compact now. " + Wording.size(freed) + " were freed."));
    }

    private String loss(Entry entry) {
        final FolderSize size = entry instanceof VaultFolder folder ? tree.sizeOf(folder) : FolderSize.EMPTY;
        return size.files() == 0
                ? "This cannot be undone."
                : Wording.files(size.files()) + " in it will be deleted too. This cannot be undone.";
    }
}
