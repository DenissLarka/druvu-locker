package com.druvu.locker.vault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import java.util.UUID;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for the vault as a file: contents of every size come back, and damage is found and worked around. */
public class SealedFileTest {

    private static final char[] PASSWORD = "correct horse battery".toCharArray();
    private static final Random RANDOM = new Random(42);
    private static final int CHUNK = SealedFile.CHUNK_SIZE;
    private static final int HEADERS_END = 2 * Header.SIZE;

    private MemoryStorage storage;
    private SealedFile file;

    @BeforeMethod
    public void create() throws IOException {
        storage = new MemoryStorage();
        file = SealedFile.create(storage, PASSWORD);
    }

    @Test
    public void aNewVaultOpensEmpty() throws IOException {
        final SealedFile opened = SealedFile.open(storage, PASSWORD);

        assertThat(opened.index().inside(Index.ROOT)).isEmpty();
        assertThat(opened.isOlderSave()).isFalse();
    }

    @Test
    public void anotherPasswordIsRefused() {
        assertThatThrownBy(() -> SealedFile.open(storage, "wrong".toCharArray()))
                .isInstanceOf(WrongPasswordException.class);
    }

    @Test(dataProvider = "sizes")
    public void aContentComesBackAfterAReopen(int size) throws IOException {
        final byte[] bytes = randomBytes(size);
        final Content content = file.store(new ByteArrayInputStream(bytes));
        file.save(withFolder("saved"));

        assertThat(content.size()).isEqualTo(size);
        assertThat(load(SealedFile.open(storage, PASSWORD), content)).isEqualTo(bytes);
    }

    @DataProvider
    public Object[][] sizes() {
        return new Object[][] {{0}, {1}, {CHUNK - 1}, {CHUNK}, {CHUNK + 1}, {3 * CHUNK + 17}};
    }

    @Test
    public void aDamagedChunkIsNotGivenOut() throws IOException {
        final Content content = file.store(new ByteArrayInputStream(randomBytes(2 * CHUNK)));
        storage.flipABit(content.position() + CHUNK + SealingKey.OVERHEAD + 100);

        final ByteArrayOutputStream out = new ByteArrayOutputStream();

        assertThatThrownBy(() -> file.load(content, out)).isInstanceOf(DamagedVaultException.class);
        assertThat(out.size()).isEqualTo(CHUNK); // the first chunk was good
    }

    @Test
    public void chunksInAnotherOrderAreNoticed() throws IOException {
        final Content content = file.store(new ByteArrayInputStream(randomBytes(2 * CHUNK)));
        final int sealedSize = CHUNK + SealingKey.OVERHEAD;
        final byte[] first = storage.read(content.position(), sealedSize);
        final byte[] second = storage.read(content.position() + sealedSize, sealedSize);
        storage.write(content.position(), second);
        storage.write(content.position() + sealedSize, first);

        assertThatThrownBy(() -> load(file, content)).isInstanceOf(DamagedVaultException.class);
    }

    @Test
    public void onlyTheHeadersAreEverWrittenOver() throws IOException {
        final MemoryStorage appendOnly = new MemoryStorage() {
            @Override
            public void write(long position, byte[] written) {
                assertThat(position < HEADERS_END || position >= size()).isTrue();
                super.write(position, written);
            }
        };

        final SealedFile checked = SealedFile.create(appendOnly, PASSWORD);
        for (int i = 0; i < 5; i++) {
            checked.store(new ByteArrayInputStream(randomBytes(100)));
            checked.save(new Index());
        }

        assertThat(SealedFile.open(appendOnly, PASSWORD).isOlderSave()).isFalse();
    }

    @Test
    public void aDamagedListOfFilesFallsBackToTheSaveBefore() throws IOException {
        file.save(withFolder("first"));
        file.save(withFolder("second"));
        storage.flipABit(storage.size() - 1); // the newest index is the last thing in the file

        final SealedFile opened = SealedFile.open(storage, PASSWORD);

        assertThat(opened.isOlderSave()).isTrue();
        assertThat(opened.index().inside(Index.ROOT)).extracting(Entry::name).containsExactly("first");

        opened.save(withFolder("third"));
        final SealedFile again = SealedFile.open(storage, PASSWORD);
        assertThat(again.isOlderSave()).isFalse();
        assertThat(again.index().inside(Index.ROOT)).extracting(Entry::name).containsExactly("third");
    }

    @Test
    public void aFileWithoutItsEndFallsBackToo() throws IOException {
        file.save(withFolder("first"));
        final long complete = storage.size();
        file.save(withFolder("second"));
        storage.cutTo(complete);

        assertThat(SealedFile.open(storage, PASSWORD).index().inside(Index.ROOT))
                .extracting(Entry::name)
                .containsExactly("first");
    }

    @Test
    public void withBothSavesDamagedTheVaultIsDamaged() throws IOException {
        final long firstIndexEnd = storage.size();
        file.save(withFolder("second"));
        storage.flipABit(firstIndexEnd - 1);
        storage.flipABit(storage.size() - 1);

        assertThatThrownBy(() -> SealedFile.open(storage, PASSWORD))
                .isInstanceOf(DamagedVaultException.class)
                .hasMessageContaining("list of files");
    }

    @Test
    public void aFileOfAnotherKindIsNotAVault() {
        final MemoryStorage text = new MemoryStorage();
        text.write(0, "just a text".repeat(1000).getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThatThrownBy(() -> SealedFile.open(text, PASSWORD)).hasMessage("This is not a vault");
        assertThatThrownBy(() -> SealedFile.open(new MemoryStorage(), PASSWORD)).hasMessage("This is not a vault");
    }

    private static Index withFolder(String name) throws IOException {
        final Index index = new Index();
        index.add(new VaultFolder(UUID.randomUUID(), Index.ROOT, name));
        return index;
    }

    private static byte[] load(SealedFile from, Content content) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        from.load(content, out);
        return out.toByteArray();
    }

    private static byte[] randomBytes(int size) {
        final byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
