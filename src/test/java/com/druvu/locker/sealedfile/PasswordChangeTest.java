package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Arrays;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the password change: one password opens the file at any moment, and afterwards never the old one. */
public class PasswordChangeTest {

    private static final char[] OLD = "the old password".toCharArray();
    private static final char[] NEW = "the new password".toCharArray();
    private static final byte[] INDEX = {1, 2, 3};

    private RecordingStorage storage;
    private SealedFile file;

    @BeforeMethod
    public void create() throws IOException {
        storage = new RecordingStorage();
        final SealingKey vaultKey = SealingKey.random();
        file = SealedFile.create(storage, PasswordLock.create(OLD, vaultKey), vaultKey, new byte[0]);
        file.save(INDEX);
    }

    @Test
    public void onlyTheNewPasswordOpensTheFile() throws IOException {
        file.changePassword(OLD, NEW);

        assertThat(opens(storage, NEW)).isTrue();
        assertThat(opens(storage, OLD)).isFalse();
        assertThat(open(storage, NEW).index()).isEqualTo(INDEX);
    }

    @Test
    public void theOldPasswordIsInNeitherHeader() throws IOException {
        file.changePassword(OLD, NEW);

        assertThat(new Headers(storage).read())
                .hasSize(2)
                .allSatisfy(
                        header -> assertThatThrownBy(() -> header.passwordLock().unlock(OLD))
                                .isInstanceOf(WrongPasswordException.class));
    }

    @Test
    public void aWrongCurrentPasswordChangesNothing() {
        final int before = storage.steps();

        assertThatThrownBy(() -> file.changePassword("a guess".toCharArray(), NEW))
                .isInstanceOf(WrongPasswordException.class);

        assertThat(storage.steps()).isEqualTo(before);
    }

    @Test
    public void aSaveAfterTheChangeKeepsTheNewPassword() throws IOException {
        file.changePassword(OLD, NEW);
        file.save(new byte[] {4});

        assertThat(open(storage, NEW).index()).containsExactly(4);
        assertThat(opens(storage, OLD)).isFalse();
    }

    @Test
    public void aCrashAtAnyPointLeavesOnePasswordThatOpensTheFile() throws IOException {
        final int start = storage.steps();
        file.changePassword(OLD, NEW);

        for (int step = start; step <= storage.steps(); step++) {
            for (MemoryStorage disk : storage.disksAfterACrashAt(step)) {
                if (opens(disk, OLD)) {
                    assertThat(opens(disk, NEW)).isFalse();
                } else {
                    assertThat(open(disk, NEW).index()).isEqualTo(INDEX);
                    assertOneLockInBothHeaders(disk); // opening it has finished the change
                }
            }
        }
    }

    @Test
    public void aFullDiskFailsTheChangeOnlyWhileTheOldPasswordStillCounts() throws IOException {
        final int stepsOfASave = 4;
        for (int step = 0; step < 2 * stepsOfASave; step++) {
            create();
            storage.fullAfter(step);
            if (step < stepsOfASave) {
                assertThatThrownBy(() -> file.changePassword(OLD, NEW)).hasMessage("No space left on device");
                storage.hasRoomAgain();
                file.save(INDEX);
                assertThat(opens(storage, OLD)).isTrue();
            } else {
                file.changePassword(OLD, NEW); // the first save is through, so the change counts
                storage.hasRoomAgain();
                assertThat(opens(storage, NEW)).isTrue();
                assertOneLockInBothHeaders(storage);
            }
        }
    }

    private static void assertOneLockInBothHeaders(Storage storage) throws IOException {
        final var headers = new Headers(storage).read();
        assertThat(headers).hasSize(2);
        assertThat(headers.getFirst().passwordLock().isSameAs(headers.getLast().passwordLock()))
                .isTrue();
    }

    private static boolean opens(Storage storage, char[] password) throws IOException {
        try {
            open(storage, password);
            return true;
        } catch (WrongPasswordException refused) {
            return false;
        }
    }

    private static SealedFile open(Storage storage, char[] password) throws IOException {
        return SealedFile.open(storage, lock -> lock.unlock(Arrays.copyOf(password, password.length)));
    }
}
