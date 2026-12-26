package com.druvu.locker.sealedfile;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.security.GeneralSecurityException;
import java.text.Normalizer;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * The vault key, sealed with a key made from the password. It also holds the settings that make that key: the method,
 * the number of rounds and the salt. A new one is made only for a new vault and for a password change.
 *
 * <p>The password itself, or a hash of it, is stored nowhere: a password is right when it opens the vault key.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class PasswordLock {

    /** Every guess of the password costs this many rounds, for an attacker too. */
    static final int ROUNDS = 600_000;

    /** A header that asks for more would only hang the app. */
    static final int MAX_ROUNDS = 10_000_000;

    private static final int PBKDF2_HMAC_SHA256 = 1;
    private static final int SALT_SIZE = 32;
    private static final int SEALED_KEY_SIZE = SealingKey.KEY_SIZE + SealingKey.OVERHEAD;
    private static final int SETTINGS_SIZE = Integer.BYTES + Integer.BYTES + SALT_SIZE + Byte.BYTES;

    static final int SIZE = SETTINGS_SIZE + SEALED_KEY_SIZE;

    private final int rounds;
    private final byte[] salt;
    private final byte[] sealedVaultKey;

    private PasswordLock(int rounds, byte[] salt, byte[] sealedVaultKey) {
        this.rounds = rounds;
        this.salt = salt;
        this.sealedVaultKey = sealedVaultKey;
    }

    /** Locks the vault key with a password, under a new salt. */
    static PasswordLock create(char[] password, SealingKey vaultKey) {
        final byte[] salt = SealingKey.randomBytes(SALT_SIZE);
        final byte[] sealedVaultKey =
                passwordKey(password, ROUNDS, salt).sealKey(vaultKey, Context.headerBytes(settings(ROUNDS, salt)));
        return new PasswordLock(ROUNDS, salt, sealedVaultKey);
    }

    /** Gives back the vault key. Slow on purpose, so never on the FX thread. */
    SealingKey unlock(char[] password) throws WrongPasswordException {
        try {
            return passwordKey(password, rounds, salt)
                    .openKey(sealedVaultKey, Context.headerBytes(settings(rounds, salt)));
        } catch (AEADBadTagException refused) {
            throw new WrongPasswordException(refused);
        }
    }

    /** Whether the other one is this lock, not merely one that the same password opens. */
    boolean isSameAs(PasswordLock other) {
        return Arrays.equals(sealedVaultKey, other.sealedVaultKey);
    }

    void writeTo(ByteBuffer header) {
        header.put(settings(rounds, salt)).put(sealedVaultKey);
    }

    static PasswordLock readFrom(ByteBuffer header) throws UnsupportedVaultException {
        final int method = header.getInt();
        if (method != PBKDF2_HMAC_SHA256) {
            throw new UnsupportedVaultException(
                    "This version does not know the vault's password method (" + method + ")");
        }
        final int rounds = header.getInt();
        if (rounds < ROUNDS || rounds > MAX_ROUNDS) {
            throw new UnsupportedVaultException("The vault's number of password rounds is out of bounds: " + rounds);
        }
        final byte[] salt = new byte[SALT_SIZE];
        header.get(salt);
        if (header.get() != 0) {
            throw new UnsupportedVaultException("The vault needs a key file, which this version does not support");
        }
        final byte[] sealedVaultKey = new byte[SEALED_KEY_SIZE];
        header.get(sealedVaultKey);
        return new PasswordLock(rounds, salt, sealedVaultKey);
    }

    /**
     * The settings as the header holds them. They are the context of the sealed vault key: a changed one opens nothing.
     */
    private static byte[] settings(int rounds, byte[] salt) {
        final byte noKeyFile = 0;
        return ByteBuffer.allocate(SETTINGS_SIZE)
                .putInt(PBKDF2_HMAC_SHA256)
                .putInt(rounds)
                .put(salt)
                .put(noKeyFile)
                .array();
    }

    private static SealingKey passwordKey(char[] password, int rounds, byte[] salt) {
        // An accented letter has two forms in Unicode, and systems differ in the one they type. NFC makes them one.
        final char[] normalised = Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC)
                .toCharArray();
        final PBEKeySpec spec = new PBEKeySpec(normalised, salt, rounds, SealingKey.KEY_SIZE * Byte.SIZE);
        try {
            return SealingKey.of(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded());
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("Making a key from the password failed", impossible);
        } finally {
            spec.clearPassword();
            Arrays.fill(normalised, '\0');
        }
    }
}
