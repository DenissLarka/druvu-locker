package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.locker.TestFolder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Random;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for names: none may lead out of its folder, and names that a disk takes for one are one. */
public class NamesTest {

    /** One character, which becomes two when it is normalised. */
    private static final String LONGER_IN_NFC = "\u0958";

    @Test(dataProvider = "badNames")
    public void aNameNoFileCouldHaveIsRefused(String name) {
        assertThatThrownBy(() -> Names.checked(name)).isInstanceOf(InvalidPathException.class);
    }

    @DataProvider
    public Object[][] badNames() {
        return new Object[][] {
            {""},
            {" "},
            {"."},
            {".."},
            {"../out"},
            {"a/b"},
            {"a\\b"},
            {"a\nb"},
            {"a\u0000b"},
            {"half a pair \ud83d"},
            {"\udd12"},
            // Windows
            {"10:30"},
            {"what?.pdf"},
            {"5 * 5"},
            {"\"quoted\""},
            {"<draft>"},
            {"a|b"},
            {"ends with a dot."},
            {"ends with a space "},
            {" starts with one"},
            {"..."},
            {"NUL"},
            {"con"},
            {"Aux.txt"},
            {"nul.tar.gz"},
            {"COM1"},
            {"lpt9.log"},
            {"com\u00b2"},
            // macOS: a character that Unicode has not given out
            {"a\u0378b"},
            // Linux counts bytes, not characters
            {"x".repeat(256)},
            {"\u0436".repeat(128)},
            {"x".repeat(250) + LONGER_IN_NFC}
        };
    }

    @Test(dataProvider = "goodNames")
    public void anOrdinaryNameIsKept(String name) {
        assertThat(Names.checked(name)).isEqualTo(name);
    }

    @DataProvider
    public Object[][] goodNames() {
        return new Object[][] {
            {"report.pdf"},
            {".hidden"},
            {"a..b"},
            {"r\u00e9sum\u00e9"},
            {"console"},
            {"nul and void"},
            {"com10"},
            {"a (2).pdf"},
            {"\u0436".repeat(127)},
            {"\ud83d\udd12 keys"}
        };
    }

    @Test
    public void namesThatOneDiskTakesForTheSameHaveOneKey() {
        assertThat(Names.key("Report.PDF")).isEqualTo(Names.key("report.pdf"));
        assertThat(Names.key("cafe\u0301")).isEqualTo(Names.key("caf\u00e9"));
    }

    @Test
    public void aNumberGoesBeforeTheEnding() {
        assertThat(Names.numbered("report.pdf", 2)).isEqualTo("report (2).pdf");
        assertThat(Names.numbered("archive.tar.gz", 3)).isEqualTo("archive.tar (3).gz");
        assertThat(Names.numbered("README", 2)).isEqualTo("README (2)");
        assertThat(Names.numbered(".hidden", 2)).isEqualTo(".hidden (2)");
    }

    @Test
    public void aLongNameStaysShortEnoughWithItsNumber() {
        assertThat(Names.numbered("x".repeat(251) + ".pdf", 12)).hasSize(255).endsWith("x (12).pdf");
    }

    @Test(dataProvider = "badNames")
    public void anyNameCanBeMadeUsable(String name) {
        final String usable = Names.usable(name);

        assertThat(Names.checked(usable)).isEqualTo(usable);
    }

    @Test(dataProvider = "goodNames")
    public void aGoodNameIsUsableAsItIs(String name) {
        assertThat(Names.usable(name)).isEqualTo(name);
    }

    @Test
    public void aNameIsNotCutInTheMiddleOfACharacter() {
        assertThat(Names.usable("x".repeat(254) + "\ud83d\udd12")).isEqualTo("x".repeat(254));
    }

    @Test
    public void whatIsWrongIsReplacedAndTheRestIsKept() {
        assertThat(Names.usable("what?.pdf")).isEqualTo("what_.pdf");
        assertThat(Names.usable("  report. ")).isEqualTo("report");
        assertThat(Names.usable("nul.tar.gz")).isEqualTo("nul_.tar.gz");
        assertThat(Names.usable("...")).isEqualTo("_");
    }

    @Test
    public void aLongNameKeepsItsEnding() {
        assertThat(Names.usable("\u0436".repeat(200) + ".pdf")).isEqualTo("\u0436".repeat(125) + ".pdf");
    }

    /** What the rules are for: whatever name there is in the vault, an export can write it. */
    @Test
    public void everyUsableNameCanBeAFile() throws IOException {
        final Random random = new Random(27);
        try (TestFolder disk = TestFolder.create()) {
            for (int i = 0; i < 3_000; i++) {
                final StringBuilder any = new StringBuilder();
                random.ints(random.nextInt(1, 300), 1, 0x20000).forEach(any::appendCodePoint);
                final Path file = disk.path().resolve(Names.usable(any.toString()));

                Files.delete(Files.createFile(file));
            }
        }
    }
}
