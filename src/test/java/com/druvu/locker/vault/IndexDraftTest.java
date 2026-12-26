package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.locker.sealedfile.Content;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.time.Instant;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the folder tree: its rules, that a draft changes on its own, and that it reads back as written. */
public class IndexDraftTest {

    private final VaultFolder papers = VaultFolder.named("papers");
    private final VaultFolder taxes = VaultFolder.named("taxes");

    private VaultFile report;
    private IndexDraft index;

    @BeforeMethod
    public void fill() throws IOException {
        report = file("report.pdf");
        index = new IndexDraft();
        index.add(index.root(), papers);
        index.add(papers, taxes);
        index.add(taxes, report);
    }

    @Test
    public void itReadsBackAsItWasWritten() throws IOException {
        final Index read = IndexFormat.read(IndexFormat.write(index));

        assertThat(read.inside(read.root())).containsExactly(papers);
        assertThat(read.inside(papers)).containsExactly(taxes);
        assertThat(read.inside(taxes)).containsExactly(report);
    }

    @Test
    public void aFolderIsSortedByNameWhateverTheCase() throws IOException {
        for (String name : new String[] {"b", "C", "a"}) {
            index.add(taxes, VaultFolder.named(name));
        }

        assertThat(index.inside(taxes)).extracting(Entry::name).containsExactly("a", "b", "C", "report.pdf");
    }

    @Test
    public void aNameIsTakenOncePerFolder() throws IOException {
        assertThatThrownBy(() -> index.add(taxes, file("REPORT.pdf"))).isInstanceOf(FileAlreadyExistsException.class);

        index.add(papers, file("report.pdf"));
        assertThatThrownBy(() -> index.move(report, papers)).isInstanceOf(FileAlreadyExistsException.class);
    }

    @Test
    public void aFreeNameIsTheNameItselfOrANumberedOne() throws IOException {
        assertThat(index.freeName(taxes, "letter.pdf")).isEqualTo("letter.pdf");
        assertThat(index.freeName(taxes, "report.pdf")).isEqualTo("report (2).pdf");

        index.add(taxes, file("report (2).pdf"));
        assertThat(index.freeName(taxes, "report.pdf")).isEqualTo("report (3).pdf");
    }

    @Test
    public void aRenamedFolderKeepsWhatIsInIt() throws IOException {
        index.replace(papers.renamed("Papers"));

        assertThat(index.inside(index.root())).extracting(Entry::name).containsExactly("Papers");
        assertThat(index.inside(papers)).containsExactly(taxes);
        assertThat(index.current(papers).name()).isEqualTo("Papers");
    }

    @Test
    public void aFolderCannotGoIntoItself() {
        assertThatThrownBy(() -> index.move(papers, papers)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> index.move(papers, taxes)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void theRootStaysAsItIs() {
        final VaultFolder root = index.root();

        assertThatThrownBy(() -> index.replace(root.renamed("mine"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> index.move(root, papers)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> index.remove(root)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void removingAFolderRemovesWhatIsInIt() throws IOException {
        index.remove(papers);

        assertThat(index.inside(index.root())).isEmpty();
        assertThatThrownBy(() -> index.current(report)).isInstanceOf(NoSuchFileException.class);
        assertThatThrownBy(() -> index.inside(taxes)).isInstanceOf(NoSuchFileException.class);
    }

    @Test
    public void aDraftChangesOnItsOwn() throws IOException {
        final IndexDraft draft = index.draft();
        draft.replace(report.renamed("other.pdf"));
        draft.move(taxes, draft.root());
        draft.remove(papers);

        assertThat(index.inside(index.root())).containsExactly(papers);
        assertThat(index.inside(taxes)).containsExactly(report);
        assertThat(draft.inside(draft.root())).containsExactly(taxes);
        assertThat(draft.inside(taxes)).extracting(Entry::name).containsExactly("other.pdf");
    }

    private static VaultFile file(String name) throws IOException {
        final Content content = Content.readFrom(new DataInputStream(new ByteArrayInputStream(new byte[32])));
        return VaultFile.named(name, Instant.parse("2026-12-26T19:30:00.123Z"), content);
    }
}
