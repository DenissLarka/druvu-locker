package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for when a clean-up is due: more than half of the vault, and more than 100 MB. */
public class SpaceTest {

    private static final long MB = 1L << 20;

    @Test(dataProvider = "spaces")
    public void aCleanUpIsDueWhenItIsWorthIt(long size, long dead, boolean due) {
        assertThat(new Space(size * MB, dead * MB).isCleanUpDue()).isEqualTo(due);
    }

    @DataProvider
    public Object[][] spaces() {
        return new Object[][] {
            {0, 0, false}, {90, 89, false}, {150, 100, false}, {150, 101, true}, {1000, 500, false}, {1000, 501, true}
        };
    }
}
