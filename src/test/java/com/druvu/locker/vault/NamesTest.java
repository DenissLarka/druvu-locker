package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.InvalidPathException;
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
            {"x".repeat(256)},
            {"half a pair \ud83d"},
            {"\udd12"},
            {"x".repeat(240) + LONGER_IN_NFC.repeat(10)}
        };
    }

    @Test(dataProvider = "goodNames")
    public void anOrdinaryNameIsKept(String name) {
        assertThat(Names.checked(name)).isEqualTo(name);
    }

    @DataProvider
    public Object[][] goodNames() {
        return new Object[][] {{"report.pdf"}, {".hidden"}, {"a..b"}, {"r\u00e9sum\u00e9"}, {"\ud83d\udd12 keys"}};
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
}
