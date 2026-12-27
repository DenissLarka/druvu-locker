package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.locker.TestFolder;
import com.druvu.locker.sealedfile.SealedFile;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Random;
import java.util.UUID;
import org.testng.annotations.Test;

/** Unit test for the index as bytes: whatever was saved can be read again, or the user could never open the vault. */
public class IndexFormatTest {

    private static final char[] PASSWORD = "correct horse battery".toCharArray();
    private static final int FOLDER = 1;
    private static final int UNKNOWN = 9;

    @Test
    public void whateverANameHoldsItIsReadAsItWasSaved() throws IOException {
        final Random random = new Random(27);
        final IndexDraft index = new IndexDraft();
        for (int i = 0; i < 5_000; i++) {
            final StringBuilder name = new StringBuilder();
            random.ints(random.nextInt(1, 300), 0, 0x3000).forEach(name::appendCodePoint);
            name.append((char) random.nextInt(0xd700, 0xe000)); // half a pair now and then
            final String usable = Names.usable(name.toString());
            index.add(index.root(), VaultFolder.named(index.freeName(index.root(), usable)));
        }

        final Index read = IndexFormat.read(IndexFormat.write(index));

        assertThat(read.inside(read.root())).isEqualTo(index.inside(index.root()));
    }

    @Test
    public void namesThatNoVaultShouldHoldAreMadeUsable() throws IOException {
        final Index read = IndexFormat.read(index(FOLDER, "../out", "a", "A", "x".repeat(300)));

        assertThat(read.inside(read.root()))
                .extracting(Entry::name)
                .containsExactly(".._out", "a", "A (2)", "x".repeat(255));
    }

    @Test
    public void aVaultWithAnUnknownKindOfEntryIsRefusedAndLetGo() throws IOException {
        try (TestFolder disk = TestFolder.create()) {
            final Path location = disk.path().resolve("vault.locker");
            SealedFile.create(location, PASSWORD, index(UNKNOWN, "a")).close();

            for (int i = 0; i < 2; i++) { // the second time it would be held by the first
                assertThatThrownBy(() -> Vault.open(location, PASSWORD))
                        .isInstanceOf(IOException.class)
                        .hasMessageContaining("newer version");
            }
        }
    }

    /** Entries of one kind at the top, each an empty folder. */
    private static byte[] index(int kind, String... names) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        final DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(names.length);
        for (String name : names) {
            final UUID id = UUID.randomUUID();
            out.writeByte(kind);
            out.writeLong(id.getMostSignificantBits());
            out.writeLong(id.getLeastSignificantBits());
            final byte[] utf8 = name.getBytes(StandardCharsets.UTF_8);
            out.writeShort(utf8.length);
            out.write(utf8);
            out.writeInt(0);
        }
        return bytes.toByteArray();
    }
}
