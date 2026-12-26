package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import org.testng.annotations.Test;

/** Unit test for sealing: a piece comes back whole, or not at all. */
public class SealingKeyTest {

    private static final byte[] PIECE = bytes("the quick brown fox");
    private static final Context CONTEXT = Context.index(1);

    private final SealingKey key = SealingKey.random();

    @Test
    public void aSealedPieceOpensWithTheSameKeyAndContext() throws AEADBadTagException {
        final byte[] sealed = key.seal(PIECE, CONTEXT);

        assertThat(sealed).hasSize(PIECE.length + SealingKey.OVERHEAD);
        assertThat(key.open(sealed, CONTEXT)).isEqualTo(PIECE);
    }

    @Test
    public void anEmptyPieceIsSealedToo() throws AEADBadTagException {
        assertThat(key.open(key.seal(new byte[0], CONTEXT), CONTEXT)).isEmpty();
    }

    @Test
    public void theSamePieceNeverLooksTheSameTwice() {
        assertThat(key.seal(PIECE, CONTEXT)).isNotEqualTo(key.seal(PIECE, CONTEXT));
    }

    @Test
    public void anotherKeyOpensNothing() {
        final byte[] sealed = key.seal(PIECE, CONTEXT);

        assertRefused(SealingKey.random(), sealed, CONTEXT);
    }

    @Test
    public void aPieceTakenForAnotherOneDoesNotOpen() {
        final byte[] sealed = key.seal(PIECE, CONTEXT);

        assertRefused(key, sealed, Context.index(2));
    }

    @Test
    public void aChangeOfAnyByteIsNoticed() {
        final byte[] sealed = key.seal(PIECE, CONTEXT);

        for (int i = 0; i < sealed.length; i++) {
            final byte[] changed = sealed.clone();
            changed[i] ^= 1;
            assertRefused(key, changed, CONTEXT);
        }
    }

    @Test
    public void aPieceCutShortIsNoticed() {
        final byte[] sealed = key.seal(PIECE, CONTEXT);

        for (int length = 0; length < sealed.length; length++) {
            assertRefused(key, Arrays.copyOf(sealed, length), CONTEXT);
        }
    }

    @Test
    public void aSealedKeyComesBackAsTheSameKey() throws AEADBadTagException {
        final SealingKey other = SealingKey.random();

        final SealingKey opened = key.openKey(key.sealKey(other, CONTEXT), CONTEXT);

        assertThat(opened.open(other.seal(PIECE, CONTEXT), CONTEXT)).isEqualTo(PIECE);
    }

    @Test
    public void makingAKeyWipesTheBytesItCameFrom() {
        final byte[] keyBytes = SealingKey.randomBytes(SealingKey.KEY_SIZE);

        assertThat(SealingKey.of(keyBytes)).isNotNull();

        assertThat(keyBytes).containsOnly(0);
    }

    private static void assertRefused(SealingKey key, byte[] sealed, Context context) {
        assertThatThrownBy(() -> key.open(sealed, context)).isInstanceOf(AEADBadTagException.class);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
