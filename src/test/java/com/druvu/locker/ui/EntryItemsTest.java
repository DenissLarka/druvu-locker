package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.locker.vault.Entry;
import com.druvu.locker.vault.SearchText;
import java.io.IOException;
import java.util.List;
import javafx.scene.control.TreeItem;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the vault as a tree: what a search finds in it, and what may be put where. */
public class EntryItemsTest {

    private TestVault vault;
    private TreeItem<Entry> all;

    @BeforeMethod
    public void fillAVault() throws IOException {
        vault = TestVault.with(
                "Contracts/2026/lease.pdf",
                "Contracts/2026/rent.pdf",
                "Contracts/policy.pdf",
                "Taxes/return.pdf",
                "Re\u0301sume\u0301.md",
                "vault notes.md");
        all = EntryItems.all(vault.vault());
    }

    @AfterMethod(alwaysRun = true)
    public void removeIt() throws IOException {
        vault.close();
    }

    @Test
    public void aFolderComesBeforeWhatIsInIt() {
        assertThat(names(all))
                .containsExactly(
                        "Contracts",
                        "2026",
                        "lease.pdf",
                        "rent.pdf",
                        "policy.pdf",
                        "R\u00e9sum\u00e9.md",
                        "Taxes",
                        "return.pdf",
                        "vault notes.md");
    }

    @Test
    public void aSearchFindsNamesAndOpensTheFoldersThatLeadToThem() {
        final TreeItem<Entry> found = found("LEASE");

        assertThat(names(found)).containsExactly("Contracts", "2026", "lease.pdf");
        assertThat(item(found, "Contracts").isExpanded()).isTrue();
        assertThat(item(found, "2026").isExpanded()).isTrue();
    }

    @Test
    public void aFolderIsFoundWithAllThatIsInIt() {
        final TreeItem<Entry> found = found("contracts");

        assertThat(names(found)).containsExactly("Contracts", "2026", "lease.pdf", "rent.pdf", "policy.pdf");
        assertThat(item(found, "Contracts").isExpanded()).isTrue();
        assertThat(item(found, "2026").isExpanded()).isFalse();
    }

    @Test
    public void bothFormsOfAnAccentAreTheSame() {
        assertThat(names(found("r\u00e9su"))).containsExactly("R\u00e9sum\u00e9.md");
        assertThat(names(found("re\u0301su"))).containsExactly("R\u00e9sum\u00e9.md");
        assertThat(names(found("resu"))).isEmpty();
    }

    @Test
    public void theVaultsOwnFolderIsNeverFound() {
        assertThat(names(found("vault"))).containsExactly("vault notes.md");
    }

    @Test
    public void aSearchLeavesTheTreeAsItIs() {
        found("lease");

        assertThat(names(all)).hasSize(9);
        assertThat(item(all, "Contracts").isExpanded()).isFalse();
    }

    @Test
    public void whatIsPutAtAFileGoesToItsFolder() {
        assertThat(EntryItems.folderAt(item(all, "2026"))).isSameAs(item(all, "2026"));
        assertThat(EntryItems.folderAt(item(all, "lease.pdf"))).isSameAs(item(all, "2026"));
        assertThat(EntryItems.folderAt(item(all, "vault notes.md"))).isSameAs(all);
        assertThat(EntryItems.folderAt(all)).isSameAs(all);
    }

    @Test
    public void anEntryMovesToAnyOtherFolder() {
        assertThat(canMove("lease.pdf", "Taxes")).isTrue();
        assertThat(canMove("lease.pdf", "Contracts")).isTrue();
        assertThat(canMove("2026", "Taxes")).isTrue();
        assertThat(EntryItems.canMove(item(all, "2026"), all)).isTrue();
    }

    @Test
    public void anEntryDoesNotMoveToWhereItIs() {
        assertThat(canMove("lease.pdf", "2026")).isFalse();
        assertThat(EntryItems.canMove(item(all, "Taxes"), all)).isFalse();
    }

    @Test
    public void aFolderDoesNotMoveIntoItself() {
        assertThat(canMove("Contracts", "Contracts")).isFalse();
        assertThat(canMove("Contracts", "2026")).isFalse();
    }

    private boolean canMove(String name, String folder) {
        return EntryItems.canMove(item(all, name), item(all, folder));
    }

    private TreeItem<Entry> found(String text) {
        return EntryItems.found(all, new SearchText(text));
    }

    private static List<String> names(TreeItem<Entry> tree) {
        return EntryItems.below(tree).map(item -> item.getValue().name()).toList();
    }

    private static TreeItem<Entry> item(TreeItem<Entry> tree, String name) {
        return EntryItems.below(tree)
                .filter(item -> item.getValue().name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
