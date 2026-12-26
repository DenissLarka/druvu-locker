package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.zip.CRC32C;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for the header: it reads back, damage and changes are told apart, and its format stays what it is. */
public class HeaderTest {

    private static final String PASSWORD = "correct horse battery";
    private static final IndexPlace PLACE = new IndexPlace(8192, 1234);
    private static final int CHECKSUM_POSITION = Header.SIZE - Integer.BYTES;

    /**
     * A header written from the description of the format by another program, on Node's crypto: the password "correct
     * horse café", save 7, the index at 8192 with 1234 bytes.
     */
    private static final String WRITTEN_ELSEWHERE = """
            4c4f434b4552000100000001000927c0404142434445464748494a4b4c4d4e4f505152535455565758595a5b5c5d
            5e5f00808182838485868788898a8b4c2aca86aaf1039eeb5e2c4963850482e4456f3ae91b72c8ede41a020db8c3
            54733e4938afc120f7707becc9adbda97f0000000000000007a0a1a2a3a4a5a6a7a8a9aaabe6187c2d45cb22bf62
            6587d3077ac40c8f643cd2968d8e4118df1b20e3008073
            """;

    private static final int WRITTEN_ELSEWHERE_CHECKSUM = 0x4b88a957;

    private SealingKey vaultKey;
    private PasswordLock passwordLock;
    private byte[] header;

    @BeforeClass
    public void writeAHeader() {
        vaultKey = SealingKey.random();
        passwordLock = PasswordLock.create(PASSWORD.toCharArray(), vaultKey);
        header = Header.write(passwordLock, 7, PLACE, vaultKey);
    }

    @Test
    public void aHeaderReadsBack() throws VaultException {
        final Header read = Header.read(header);

        assertThat(header).hasSize(Header.SIZE);
        assertThat(read.saveNumber()).isEqualTo(7);
        assertThat(read.indexPlace(read.passwordLock().unlock(PASSWORD.toCharArray())))
                .isEqualTo(PLACE);
    }

    @Test
    public void aHeaderWrittenByAnotherProgramReadsToo() throws VaultException {
        final ByteBuffer elsewhere = ByteBuffer.allocate(Header.SIZE);
        elsewhere.put(HexFormat.of().parseHex(WRITTEN_ELSEWHERE.replace("\n", "")));
        elsewhere.putInt(CHECKSUM_POSITION, WRITTEN_ELSEWHERE_CHECKSUM);

        final Header read = Header.read(elsewhere.array());

        assertThat(read.saveNumber()).isEqualTo(7);
        assertThat(read.indexPlace(read.passwordLock().unlock("correct horse caf\u00e9".toCharArray())))
                .isEqualTo(PLACE);
    }

    @Test
    public void oneFlippedBitAnywhereIsDamage() {
        for (int bit = 0; bit < Header.SIZE * Byte.SIZE; bit++) {
            final byte[] damaged = header.clone();
            damaged[bit / Byte.SIZE] ^= (byte) (1 << bit % Byte.SIZE);
            assertThatThrownBy(() -> Header.read(damaged)).isInstanceOf(DamagedVaultException.class);
        }
    }

    @Test
    public void aHalfWrittenHeaderIsDamage() {
        final byte[] next = Header.write(passwordLock, 8, new IndexPlace(9426, 1300), vaultKey);

        for (int written = 512; written < Header.SIZE; written += 512) {
            final byte[] firstPart = header.clone();
            System.arraycopy(next, 0, firstPart, 0, written);
            assertThatThrownBy(() -> Header.read(firstPart)).isInstanceOf(DamagedVaultException.class);

            final byte[] lastPart = next.clone();
            System.arraycopy(header, 0, lastPart, 0, written);
            assertThatThrownBy(() -> Header.read(lastPart)).isInstanceOf(DamagedVaultException.class);
        }
    }

    @Test
    public void aFileOfAnotherKindIsNotAVault() {
        assertThatThrownBy(() -> Header.read(new byte[Header.SIZE])).hasMessage("This is not a vault");
        assertThatThrownBy(() -> Header.read(Arrays.copyOf(header, 100))).hasMessage("This is not a vault");
    }

    @Test
    public void anotherFormatIsRefusedWithThatReason() {
        assertThatThrownBy(() -> Header.read(changedOnPurpose(7)))
                .isInstanceOf(UnsupportedVaultException.class)
                .hasMessageContaining("format 0");
    }

    /** Someone who repairs the checksum after a change to the password's part gets no further than a wrong password. */
    @Test(dataProvider = "passwordParts")
    public void aChangeOfThePasswordPartOpensNothing(String part, int position) throws VaultException {
        final Header read = Header.read(changedOnPurpose(position));

        assertThatThrownBy(() -> read.passwordLock().unlock(PASSWORD.toCharArray()))
                .as(part)
                .isInstanceOf(WrongPasswordException.class);
    }

    @DataProvider
    public Object[][] passwordParts() {
        return new Object[][] {
            {"the rounds", 15}, {"the salt", 16}, {"the sealed vault key", 49}, {"its check value", 108}
        };
    }

    @Test(dataProvider = "saveParts")
    public void aChangeOfTheSavePartIsFoundAfterTheUnlock(String part, int position) throws VaultException {
        final Header read = Header.read(changedOnPurpose(position));
        final SealingKey opened = read.passwordLock().unlock(PASSWORD.toCharArray());

        assertThatThrownBy(() -> read.indexPlace(opened)).as(part).isInstanceOf(DamagedVaultException.class);
    }

    @DataProvider
    public Object[][] saveParts() {
        return new Object[][] {{"the save number", 116}, {"the index's place", 117}, {"its check value", 160}};
    }

    private byte[] changedOnPurpose(int position) {
        final byte[] changed = header.clone();
        changed[position] ^= 1;
        final CRC32C checksum = new CRC32C();
        checksum.update(changed, 0, CHECKSUM_POSITION);
        ByteBuffer.wrap(changed).putInt(CHECKSUM_POSITION, (int) checksum.getValue());
        return changed;
    }
}
