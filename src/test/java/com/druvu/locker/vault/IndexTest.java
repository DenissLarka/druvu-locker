package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.time.Instant;
import java.util.UUID;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the folder tree: its rules, and that it reads back as it was written. */
public class IndexTest {

    private final VaultFolder papers = folder(Index.ROOT, "papers");
    private final VaultFolder taxes = folder(papers.id(), "taxes");
    private final VaultFile report = file(taxes.id(), "report.pdf");

    private Index index;

    @BeforeMethod
    public void fill() throws IOException {
        index = new Index();
        index.add(papers);
        index.add(taxes);
        index.add(report);
    }

    @Test
    public void itReadsBackAsItWasWritten() throws IOException {
        final Index read = Index.fromBytes(index.toBytes());

        assertThat(read.inside(Index.ROOT)).containsExactly(papers);
        assertThat(read.inside(papers.id())).containsExactly(taxes);
        assertThat(read.inside(taxes.id())).containsExactly(report);
    }

    @Test
    public void aFolderIsSortedByNameWhateverTheCase() throws IOException {
        for (String name : new String[] {"b", "C", "a"}) {
            index.add(folder(taxes.id(), name));
        }

        assertThat(index.inside(taxes.id())).extracting(Entry::name).containsExactly("a", "b", "C", "report.pdf");
    }

    @Test
    public void aNameIsTakenOncePerFolder() throws IOException {
        assertThatThrownBy(() -> index.add(file(taxes.id(), "REPORT.pdf")))
                .isInstanceOf(FileAlreadyExistsException.class);

        index.add(file(papers.id(), "report.pdf"));
        assertThat(index.freeName(taxes.id(), "report.pdf")).isEqualTo("report (2).pdf");
    }

    @Test
    public void anEntryMayChangeTheCaseOfItsOwnName() throws IOException {
        index.replace(new VaultFolder(papers.id(), Index.ROOT, "Papers"));

        assertThat(index.inside(Index.ROOT)).extracting(Entry::name).containsExactly("Papers");
        assertThat(index.inside(papers.id())).containsExactly(taxes);
    }

    @Test
    public void aFolderCannotGoIntoItself() {
        assertThatThrownBy(() -> index.replace(new VaultFolder(papers.id(), papers.id(), "papers")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> index.replace(new VaultFolder(papers.id(), taxes.id(), "papers")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void removingAFolderRemovesWhatIsInIt() throws IOException {
        index.remove(papers.id());

        assertThat(index.inside(Index.ROOT)).isEmpty();
        assertThatThrownBy(() -> index.get(report.id())).isInstanceOf(NoSuchFileException.class);
        assertThatThrownBy(() -> index.inside(taxes.id())).isInstanceOf(NoSuchFileException.class);
    }

    @Test
    public void aCopyChangesOnItsOwn() throws IOException {
        index.copy().remove(papers.id());

        assertThat(index.inside(taxes.id())).containsExactly(report);
    }

    private static VaultFolder folder(UUID folder, String name) {
        return new VaultFolder(UUID.randomUUID(), folder, name);
    }

    private static VaultFile file(UUID folder, String name) {
        final Instant time = Instant.parse("2026-12-26T19:30:00.123Z");
        return new VaultFile(
                UUID.randomUUID(), folder, name, time, time.minusSeconds(60), new Content(UUID.randomUUID(), 8192, 5));
    }
}
