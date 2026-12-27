package com.druvu.locker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.lib.fx.exec.FxExec;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.LogRecord;
import org.testng.annotations.Test;

/** Unit test for the log: a failure is in it, but no name from the vault. */
public class LogPrivacyTest {

    @Test
    public void aFailureIsLoggedWithoutNames() {
        final List<LogRecord> logged;
        try (TestLog log = TestLog.listen()) {
            LogPrivacy.setUp();
            final CompletableFuture<Object> failed = new FxExec().supply("rename salary.pdf", () -> {
                throw new IOException("salary.pdf is gone", new IOException("salary.pdf"));
            });
            assertThatThrownBy(failed::join).hasRootCauseMessage("salary.pdf");
            logged = log.entries();
        }

        assertThat(logged).hasSize(1);
        assertThat(logged.getFirst().getThrown()).isNull();
        assertThat(logged.getFirst().getMessage())
                .contains("java.io.IOException", "LogPrivacyTest")
                .doesNotContain("salary");
    }
}
