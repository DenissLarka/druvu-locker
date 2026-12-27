package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Path;
import org.testng.annotations.Test;

/** Unit test for paths as the user reads and types them. */
public class HomePathTest {

    private static final Path HOME = Path.of(System.getProperty("user.home"));
    private static final Path OUTSIDE = HOME.resolveSibling("somebody else").resolve("my.locker");

    @Test
    public void theHomeFolderIsShownShort() {
        assertThat(HomePath.shown(HomePath.of("my.locker"))).isEqualTo("~" + File.separator + "my.locker");
        assertThat(HomePath.shown(OUTSIDE)).isEqualTo(OUTSIDE.toString());
    }

    @Test
    public void whatIsShownCanBeTyped() {
        assertThat(HomePath.parse(HomePath.shown(HomePath.of("my.locker")))).isEqualTo(HOME.resolve("my.locker"));
        assertThat(HomePath.parse(HomePath.shown(OUTSIDE))).isEqualTo(OUTSIDE);
    }

    @Test
    public void aBareNameGoesToTheHomeFolder() {
        assertThat(HomePath.parse(" my.locker ")).isEqualTo(HOME.resolve("my.locker"));
        assertThat(HomePath.parse("~/a/../my.locker")).isEqualTo(HOME.resolve("my.locker"));
    }
}
