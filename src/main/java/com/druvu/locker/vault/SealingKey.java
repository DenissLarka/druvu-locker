package com.druvu.locker.vault;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * A 256-bit key that seals pieces of data and opens them again, with AES-GCM. A vault has two: the vault key seals the
 * data, the password key seals only the vault key.
 *
 * <p>A sealed piece is a random nonce, the encrypted bytes and a check value. Opening fails when any of it was changed,
 * when the key is another one, or when the piece is not what the caller takes it for. The last is the job of the
 * <em>context</em>: bytes that say what the piece is. They are not stored with it, and opening needs the same ones.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class SealingKey {

    static final int KEY_SIZE = 32;

    private static final int NONCE_SIZE = 12;
    private static final int CHECK_SIZE = 16;

    /** How much longer a sealed piece is than the piece itself. */
    static final int OVERHEAD = NONCE_SIZE + CHECK_SIZE;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKey key;

    private SealingKey(byte[] keyBytes) {
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    /** Makes a key from the bytes and wipes them. */
    static SealingKey of(byte[] keyBytes) {
        if (keyBytes.length != KEY_SIZE) {
            throw new IllegalArgumentException("A key has " + KEY_SIZE + " bytes, not " + keyBytes.length);
        }
        final SealingKey made = new SealingKey(keyBytes);
        Arrays.fill(keyBytes, (byte) 0);
        return made;
    }

    static SealingKey random() {
        return of(randomBytes(KEY_SIZE));
    }

    static byte[] randomBytes(int count) {
        final byte[] bytes = new byte[count];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    byte[] seal(byte[] piece, byte[] context) {
        // Never the same nonce twice under one key: that would break AES-GCM. 96 random bits are safe for 2^32 pieces.
        final byte[] nonce = randomBytes(NONCE_SIZE);
        final byte[] sealed = Arrays.copyOf(nonce, piece.length + OVERHEAD);
        try {
            final Cipher cipher = cipher(Cipher.ENCRYPT_MODE, nonce, context);
            cipher.doFinal(piece, 0, piece.length, sealed, NONCE_SIZE);
            return sealed;
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("Sealing failed", impossible);
        }
    }

    /** @throws AEADBadTagException when the piece was changed, or the key or the context is another one */
    byte[] open(byte[] sealed, byte[] context) throws AEADBadTagException {
        if (sealed.length < OVERHEAD) {
            throw new AEADBadTagException("Too short for a sealed piece: " + sealed.length + " bytes");
        }
        try {
            final Cipher cipher = cipher(Cipher.DECRYPT_MODE, Arrays.copyOf(sealed, NONCE_SIZE), context);
            return cipher.doFinal(sealed, NONCE_SIZE, sealed.length - NONCE_SIZE);
        } catch (AEADBadTagException changed) {
            throw changed;
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException("Opening failed", impossible);
        }
    }

    /** Seals another key with this one. */
    byte[] sealKey(SealingKey other, byte[] context) {
        final byte[] keyBytes = other.key.getEncoded();
        try {
            return seal(keyBytes, context);
        } finally {
            Arrays.fill(keyBytes, (byte) 0);
        }
    }

    /** Opens a key sealed by {@link #sealKey}. */
    SealingKey openKey(byte[] sealedKey, byte[] context) throws AEADBadTagException {
        return of(open(sealedKey, context));
    }

    private Cipher cipher(int mode, byte[] nonce, byte[] context) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(CHECK_SIZE * Byte.SIZE, nonce));
        cipher.updateAAD(context);
        return cipher;
    }
}
