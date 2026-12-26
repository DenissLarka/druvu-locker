package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import javax.crypto.AEADBadTagException;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for the password lock: only the password opens the vault key, and unknown settings are refused. */
public class PasswordLockTest {

    private static final int ROUNDS_POSITION = 4;
    private static final int KEY_FILE_POSITION = 40;

    private final SealingKey vaultKey = SealingKey.random();

    @Test
    public void thePasswordGivesBackTheVaultKey() throws WrongPasswordException {
        final PasswordLock lock = PasswordLock.create(password("correct horse battery"), vaultKey);

        assertIsVaultKey(lock.unlock(password("correct horse battery")));
    }

    @Test(dataProvider = "wrongPasswords")
    public void anotherPasswordIsRefused(String wrong) {
        final PasswordLock lock = PasswordLock.create(password("correct horse battery"), vaultKey);

        assertThatThrownBy(() -> lock.unlock(password(wrong)))
                .isInstanceOf(WrongPasswordException.class)
                .hasMessage("Wrong password");
    }

    @DataProvider
    public Object[][] wrongPasswords() {
        return new Object[][] {{""}, {"correct horse"}, {"Correct horse battery"}, {"correct horse battery "}};
    }

    @Test
    public void anAccentedLetterMayBeTypedInBothOfItsForms() throws WrongPasswordException {
        final String oneCharacter = "caf\u00e9";
        final String letterAndAccent = "cafe\u0301";

        final PasswordLock lock = PasswordLock.create(password(oneCharacter), vaultKey);

        assertIsVaultKey(lock.unlock(password(letterAndAccent)));
    }

    @Test
    public void aNewPasswordKeepsTheVaultKey() throws WrongPasswordException {
        final PasswordLock before = PasswordLock.create(password("old password"), vaultKey);

        final PasswordLock after =
                PasswordLock.create(password("new password"), before.unlock(password("old password")));

        assertIsVaultKey(after.unlock(password("new password")));
        assertThatThrownBy(() -> after.unlock(password("old password"))).isInstanceOf(WrongPasswordException.class);
    }

    @Test
    public void twoVaultsWithOnePasswordShareNothing() {
        final byte[] one = written(PasswordLock.create(password("same"), vaultKey));
        final byte[] two = written(PasswordLock.create(password("same"), vaultKey));

        assertThat(ByteBuffer.wrap(one, 8, 32)).isNotEqualTo(ByteBuffer.wrap(two, 8, 32)); // the salts
        assertThat(ByteBuffer.wrap(one, 41, 60)).isNotEqualTo(ByteBuffer.wrap(two, 41, 60)); // the sealed vault keys
    }

    @Test
    public void aWrittenLockReadsBack() throws VaultException {
        final byte[] written = written(PasswordLock.create(password("secret"), vaultKey));

        assertIsVaultKey(PasswordLock.readFrom(ByteBuffer.wrap(written)).unlock(password("secret")));
    }

    @Test(dataProvider = "roundsOutOfBounds")
    public void roundsOutOfBoundsAreRefusedBeforeAnyWork(int rounds) {
        final ByteBuffer written = ByteBuffer.wrap(written(PasswordLock.create(password("secret"), vaultKey)));
        written.putInt(ROUNDS_POSITION, rounds);

        assertThatThrownBy(() -> PasswordLock.readFrom(written))
                .isInstanceOf(UnsupportedVaultException.class)
                .hasMessageContaining(String.valueOf(rounds));
    }

    @DataProvider
    public Object[][] roundsOutOfBounds() {
        return new Object[][] {
            {-1}, {0}, {1}, {PasswordLock.ROUNDS - 1}, {PasswordLock.MAX_ROUNDS + 1}, {Integer.MAX_VALUE}
        };
    }

    @Test
    public void aVaultThatNeedsAKeyFileIsRefusedWithThatReason() {
        final ByteBuffer written = ByteBuffer.wrap(written(PasswordLock.create(password("secret"), vaultKey)));
        written.put(KEY_FILE_POSITION, (byte) 1);

        assertThatThrownBy(() -> PasswordLock.readFrom(written))
                .isInstanceOf(UnsupportedVaultException.class)
                .hasMessageContaining("key file");
    }

    @Test
    public void anUnknownPasswordMethodIsRefused() {
        final ByteBuffer written = ByteBuffer.wrap(written(PasswordLock.create(password("secret"), vaultKey)));
        written.putInt(0, 2);

        assertThatThrownBy(() -> PasswordLock.readFrom(written))
                .isInstanceOf(UnsupportedVaultException.class)
                .hasMessageContaining("password method");
    }

    private void assertIsVaultKey(SealingKey key) {
        final byte[] piece = "a piece".getBytes(StandardCharsets.UTF_8);
        try {
            assertThat(key.open(vaultKey.seal(piece, Context.index(1)), Context.index(1)))
                    .isEqualTo(piece);
        } catch (AEADBadTagException another) {
            throw new AssertionError("This is not the vault key", another);
        }
    }

    private static byte[] written(PasswordLock lock) {
        final ByteBuffer bytes = ByteBuffer.allocate(PasswordLock.SIZE);
        lock.writeTo(bytes);
        assertThat(bytes.hasRemaining()).isFalse();
        return bytes.array();
    }

    private static char[] password(String text) {
        return text.toCharArray();
    }
}
