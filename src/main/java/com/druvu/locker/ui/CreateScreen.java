package com.druvu.locker.ui;

import com.druvu.lib.fx.exec.FxExec;
import com.druvu.locker.vault.Vault;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;

/**
 * The first screen of a new user: where the vault goes, and its password.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class CreateScreen implements Screen {

    private static final String OFFERED_NAME = "vault";

    private final FormScreen form;
    private final TextField location = new TextField(HomePath.shown(offeredIn(HomePath.of(""))));
    private final NewPassword password = new NewPassword(
            "Password", "Nothing else opens the vault. Write the password down and keep it in a safe place.");
    private final VaultKeeper keeper;
    private final Consumer<Vault> onCreated;

    /**
     * @param onCreated gets the new vault, open, on the FX thread
     * @param onOpenExisting the user has a vault already
     */
    CreateScreen(FxExec exec, VaultKeeper keeper, Consumer<Vault> onCreated, Runnable onOpenExisting) {
        this.keeper = keeper;
        this.onCreated = onCreated;

        final Button choose = new Button("Choose...");
        choose.setOnAction(pressed -> choose());

        form = new FormScreen(exec, "New vault", Form.WIDE);
        form.add(Fields.hint("One encrypted file that holds your files and folders."));
        form.add(Fields.labelled("Where it goes", location, Fields.beside(location, choose)));
        form.add(password.node());
        form.addAction(
                "Create vault",
                "Creating...",
                password.completeProperty()
                        .and(Bindings.createBooleanBinding(
                                () -> !location.getText().isBlank(), location.textProperty())),
                this::create);
        form.addWayOut("Open an existing vault...", onOpenExisting);
    }

    @Override
    public Node node() {
        return form.node();
    }

    @Override
    public void shown() {
        location.requestFocus();
    }

    private void create() {
        final String typed = location.getText();
        final char[] chosen = password.password();
        form.run("create the vault", () -> keeper.create(HomePath.parse(typed), chosen), onCreated);
    }

    private void choose() {
        DiskChooser.newVault(form.node().getScene().getWindow(), typedOrOffered())
                .ifPresent(chosen -> location.setText(HomePath.shown(chosen)));
    }

    private Path typedOrOffered() {
        try {
            final Path typed = HomePath.parse(location.getText());
            return Files.isDirectory(typed) ? offeredIn(typed) : typed;
        } catch (InvalidPathException unfinished) {
            return offeredIn(HomePath.of(""));
        }
    }

    /** A place in the folder where nothing is yet: the user may have a vault and want another one. */
    static Path offeredIn(Path folder) {
        Path offered = folder.resolve(OFFERED_NAME + DiskChooser.VAULT_ENDING);
        for (int number = 2; Files.exists(offered); number++) {
            offered = folder.resolve(OFFERED_NAME + " (" + number + ")" + DiskChooser.VAULT_ENDING);
        }
        return offered;
    }
}
