package com.druvu.locker.sealedfile;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32C;
import javax.crypto.AEADBadTagException;

/**
 * One of the two headers at the start of the vault: the password lock, the number of the save that wrote it, and the
 * sealed place of the index.
 *
 * <p>The checksum in its last bytes finds damage, such as a header that a crash left half written, before any password
 * is asked. It does not stop anyone who changes the header on purpose: that is found when the sealed parts are opened.
 *
 * <p>Every later format keeps the mark, the version and the checksum where they are.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Header {

    static final int SIZE = 4096;

    private static final byte[] MARK = "LOCKER".getBytes(StandardCharsets.US_ASCII);
    private static final short VERSION = 1;
    private static final int PLACE_POSITION = MARK.length + Short.BYTES + PasswordLock.SIZE + Long.BYTES;
    private static final int PLACE_SIZE = 2 * Long.BYTES;
    private static final int CHECKSUM_POSITION = SIZE - Integer.BYTES;

    private final PasswordLock passwordLock;
    private final long saveNumber;
    /** Everything before the sealed place, which is its context. */
    private final Context beforePlace;

    private final byte[] sealedPlace;

    private Header(PasswordLock passwordLock, long saveNumber, Context beforePlace, byte[] sealedPlace) {
        this.passwordLock = passwordLock;
        this.saveNumber = saveNumber;
        this.beforePlace = beforePlace;
        this.sealedPlace = sealedPlace;
    }

    /** The bytes of a new header. */
    static byte[] write(PasswordLock passwordLock, long saveNumber, IndexPlace place, SealingKey vaultKey) {
        final ByteBuffer header = ByteBuffer.allocate(SIZE);
        header.put(MARK).putShort(VERSION);
        passwordLock.writeTo(header);
        header.putLong(saveNumber);

        final byte[] beforePlace = Arrays.copyOf(header.array(), PLACE_POSITION);
        final byte[] plainPlace = ByteBuffer.allocate(PLACE_SIZE)
                .putLong(place.position())
                .putLong(place.size())
                .array();
        header.put(vaultKey.seal(plainPlace, Context.headerBytes(beforePlace)));

        return header.putInt(CHECKSUM_POSITION, checksum(header.array())).array();
    }

    /**
     * Reads what needs no password.
     *
     * @throws DamagedVaultException when the bytes are not a header, or not as they were written
     * @throws UnsupportedVaultException when the header is whole, but asks for something this version cannot do
     */
    static Header read(byte[] bytes) throws DamagedVaultException, UnsupportedVaultException {
        if (bytes.length != SIZE || !Arrays.equals(bytes, 0, MARK.length, MARK, 0, MARK.length)) {
            throw new DamagedVaultException("This is not a vault");
        }
        final ByteBuffer header = ByteBuffer.wrap(bytes);
        if (header.getInt(CHECKSUM_POSITION) != checksum(bytes)) {
            throw new DamagedVaultException("The vault's header is damaged");
        }
        final short version = header.position(MARK.length).getShort();
        if (version != VERSION) {
            throw new UnsupportedVaultException(
                    "The vault has the format " + version + ", which this version cannot read");
        }
        final PasswordLock passwordLock = PasswordLock.readFrom(header);
        final long saveNumber = header.getLong();
        final byte[] sealedPlace = new byte[PLACE_SIZE + SealingKey.OVERHEAD];
        header.get(sealedPlace);
        final Context beforePlace = Context.headerBytes(Arrays.copyOf(bytes, PLACE_POSITION));
        return new Header(passwordLock, saveNumber, beforePlace, sealedPlace);
    }

    PasswordLock passwordLock() {
        return passwordLock;
    }

    /** One higher at every save: of two good headers, the higher one is the current one. */
    long saveNumber() {
        return saveNumber;
    }

    /** @throws DamagedVaultException when anything before the place was changed, or the place itself */
    IndexPlace indexPlace(SealingKey vaultKey) throws DamagedVaultException {
        try {
            final ByteBuffer place = ByteBuffer.wrap(vaultKey.open(sealedPlace, beforePlace));
            return new IndexPlace(place.getLong(), place.getLong());
        } catch (AEADBadTagException changed) {
            throw new DamagedVaultException("The vault's header was changed", changed);
        }
    }

    private static int checksum(byte[] header) {
        final CRC32C checksum = new CRC32C();
        checksum.update(header, 0, CHECKSUM_POSITION);
        return (int) checksum.getValue();
    }
}
