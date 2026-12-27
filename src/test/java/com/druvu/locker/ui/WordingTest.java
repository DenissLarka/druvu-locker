package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.locker.vault.FolderSize;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for sizes, counts and dates as text, on a computer that speaks another language than the app. */
public class WordingTest {

    private Locale before;

    @BeforeMethod
    public void speakGerman() {
        before = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
    }

    @AfterMethod(alwaysRun = true)
    public void speakAsBefore() {
        Locale.setDefault(before);
    }

    @Test
    public void aSizeHasTheUnitThatFits() {
        assertThat(Wording.size(0)).isEqualTo("0 bytes");
        assertThat(Wording.size(1)).isEqualTo("1 byte");
        assertThat(Wording.size(999)).isEqualTo("999 bytes");
        assertThat(Wording.size(1_000)).isEqualTo("1 KB");
        assertThat(Wording.size(2_400_000)).isEqualTo("2.4 MB");
        assertThat(Wording.size(1_300_000_000)).isEqualTo("1.3 GB");
        assertThat(Wording.size(214_000_000_000L)).isEqualTo("214 GB");
        assertThat(Wording.size(5_000_000_000_000_000L)).isEqualTo("5000 TB");
    }

    @Test
    public void aSizeThatRoundsUpToTheNextUnitIsInThatUnit() {
        assertThat(Wording.size(999_949)).isEqualTo("999.9 KB");
        assertThat(Wording.size(999_950)).isEqualTo("1 MB");
        assertThat(Wording.size(999_999_999)).isEqualTo("1 GB");
    }

    @Test
    public void filesAreCounted() {
        assertThat(Wording.files(0)).isEqualTo("0 files");
        assertThat(Wording.files(1)).isEqualTo("1 file");
        assertThat(Wording.files(12)).isEqualTo("12 files");
        assertThat(Wording.files(10_000)).isEqualTo("10,000 files");
        assertThat(Wording.size(new FolderSize(214, 1_300_000_000))).isEqualTo("214 files, 1.3 GB");
    }

    @Test
    public void aMomentIsInTheTimeOfThisComputer() {
        final LocalDateTime afternoon = LocalDateTime.of(2026, 12, 3, 14, 8);

        assertThat(Wording.moment(afternoon.atZone(ZoneId.systemDefault()).toInstant()))
                .isEqualTo("3 Dec 2026, 14:08");
    }
}
