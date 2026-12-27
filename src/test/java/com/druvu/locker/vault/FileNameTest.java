package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;

import org.testng.annotations.Test;

/** Unit test for a name in its two parts. */
public class FileNameTest {

    @Test
    public void theLastDotStartsTheEnding() {
        assertThat(FileName.of("report.pdf")).isEqualTo(new FileName("report", ".pdf"));
        assertThat(FileName.of("backup.tar.gz")).isEqualTo(new FileName("backup.tar", ".gz"));
        assertThat(FileName.of("README")).isEqualTo(new FileName("README", ""));
        assertThat(FileName.of(".profile")).isEqualTo(new FileName(".profile", ""));
    }

    @Test
    public void aDotInASentenceStartsNoEnding() {
        assertThat(FileName.of("v1. The last one")).isEqualTo(new FileName("v1. The last one", ""));
        assertThat(FileName.of("a." + "b".repeat(100)).ending()).isEmpty();
    }
}
