package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.locker.TestFolder;
import java.io.IOException;
import java.nio.file.Path;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the remembered place of the vault: what stands in the way of it never stands in the way of the app. */
public class LastVaultTest {

    private TestFolder folder;
    private Path file;

    @BeforeMethod
    public void makeAFolder() throws IOException {
        folder = TestFolder.create();
        file = folder.path().resolve("app.properties");
    }

    @AfterMethod(alwaysRun = true)
    public void removeTheFolder() throws IOException {
        folder.close();
    }

    @Test
    public void theNextRunKnowsThePlace() {
        assertThat(new LastVault(new Prefs(file)).location()).isEmpty();

        final Path vault = folder.path().resolve("my vault.locker");
        new LastVault(new Prefs(file)).remember(vault);

        assertThat(new LastVault(new Prefs(file)).location()).contains(vault);
    }

    @Test
    public void aPlaceThatNoFileCanHaveIsNone() {
        final Prefs prefs = new Prefs(file);
        prefs.put("vault.location", "\0");

        assertThat(new LastVault(prefs).location()).isEmpty();
    }

    @Test
    public void preferencesThatCannotBeWrittenAreNoFailure() throws IOException {
        final Path noFolder = folder.file("a file", "");
        final LastVault lastVault = new LastVault(new Prefs(noFolder.resolve("app.properties")));

        lastVault.remember(file);

        assertThat(lastVault.location()).as("in this run").contains(file);
    }
}
