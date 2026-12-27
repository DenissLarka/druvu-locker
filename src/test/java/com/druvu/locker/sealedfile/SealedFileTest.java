package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Unit test for the sealed file: contents of every size come back, and damage is found and worked around. */
public class SealedFileTest {

    private static final Random RANDOM = new Random(42);
    private static final int CHUNK = Contents.CHUNK_SIZE;

    private final SealingKey vaultKey = SealingKey.random();
    private final PasswordLock passwordLock = PasswordLock.create("correct horse battery".toCharArray(), vaultKey);

    private MemoryStorage storage;
    private SealedFile file;

    @BeforeMethod
    public void create() throws IOException {
        storage = new MemoryStorage();
        file = SealedFile.create(storage, passwordLock, vaultKey, bytes("empty"));
    }

    @Test
    public void aNewFileHasItsFirstIndex() throws IOException {
        assertThat(open().index()).isEqualTo(bytes("empty"));
        assertThat(open().isOlderSave()).isFalse();
    }

    @Test
    public void thePasswordOpensIt() throws IOException {
        assertThat(SealedFile.open(storage, lock -> lock.unlock("correct horse battery".toCharArray()))
                        .index())
                .isEqualTo(bytes("empty"));
        assertThatThrownBy(() -> SealedFile.open(storage, lock -> lock.unlock("wrong".toCharArray())))
                .isInstanceOf(WrongPasswordException.class);
    }

    @Test
    public void whatWasNotSavedCanBeDropped() throws IOException {
        final byte[] kept = randomBytes(100);
        final Content content = file.store(new ByteArrayInputStream(kept));
        file.save(bytes("saved"));
        final long before = file.size();
        file.dropUnsaved();
        assertThat(file.size()).isEqualTo(before);

        file.store(new ByteArrayInputStream(randomBytes(2 * CHUNK)));
        file.dropUnsaved();

        assertThat(file.size()).isEqualTo(before);
        file.save(bytes("later"));
        final ByteArrayOutputStream loaded = new ByteArrayOutputStream();
        open().load(content, loaded);
        assertThat(loaded.toByteArray()).isEqualTo(kept);
        assertThat(open().index()).isEqualTo(bytes("later"));
    }

    @Test
    public void afterACleanUpOnlyWhatCameLaterIsDropped() throws IOException {
        file.store(new ByteArrayInputStream(randomBytes(CHUNK)));
        file.save(bytes("a dead content"));
        file.cleanUp(copier -> bytes("clean"));
        final long clean = file.size();

        file.store(new ByteArrayInputStream(randomBytes(100)));
        file.dropUnsaved();

        assertThat(file.size()).isEqualTo(clean);
        assertThat(open().index()).isEqualTo(bytes("clean"));
    }

    @Test(dataProvider = "sizes")
    public void aContentComesBackAfterAReopen(int size) throws IOException {
        final byte[] bytes = randomBytes(size);
        final Content content = file.store(new ByteArrayInputStream(bytes));
        file.save(bytes("saved"));

        assertThat(content.size()).isEqualTo(size);
        assertThat(load(open(), content)).isEqualTo(bytes);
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
        storage.put(content.position(), second);
        storage.put(content.position() + sealedSize, first);

        assertThatThrownBy(() -> load(file, content)).isInstanceOf(DamagedVaultException.class);
    }

    @Test
    public void aChunkOfAnotherContentIsNoticed() throws IOException {
        final Content one = file.store(new ByteArrayInputStream(randomBytes(100)));
        final Content two = file.store(new ByteArrayInputStream(randomBytes(100)));
        storage.put(one.position(), storage.read(two.position(), 100 + SealingKey.OVERHEAD));

        assertThatThrownBy(() -> load(file, one)).isInstanceOf(DamagedVaultException.class);
    }

    @Test
    public void aDamagedIndexFallsBackToTheSaveBefore() throws IOException {
        file.save(bytes("first"));
        file.save(bytes("second"));
        storage.flipABit(storage.size() - 1); // the newest index is the last thing in the file

        final SealedFile opened = open();

        assertThat(opened.isOlderSave()).isTrue();
        assertThat(opened.index()).isEqualTo(bytes("first"));

        opened.save(bytes("third"));
        assertThat(open().isOlderSave()).isFalse();
        assertThat(open().index()).isEqualTo(bytes("third"));
    }

    @Test
    public void aFileWithoutItsEndFallsBackToo() throws IOException {
        file.save(bytes("first"));
        final long complete = storage.size();
        file.save(bytes("second"));
        storage.cutTo(complete);

        assertThat(open().isOlderSave()).isTrue();
        assertThat(open().index()).isEqualTo(bytes("first"));
    }

    @Test
    public void withBothSavesDamagedTheFileIsDamaged() throws IOException {
        final long firstIndexEnd = storage.size();
        file.save(bytes("second"));
        storage.flipABit(firstIndexEnd - 1);
        storage.flipABit(storage.size() - 1);

        assertThatThrownBy(this::open).isInstanceOf(DamagedVaultException.class).hasMessageContaining("list of files");
    }

    @Test
    public void aFileOfAnotherKindIsNotAVault() {
        storage.put(0, bytes("just a text ".repeat(1000)));
        assertThatThrownBy(this::open).hasMessage("This is not a vault");

        storage.cutTo(0);
        assertThatThrownBy(this::open).hasMessage("This is not a vault");
    }

    private SealedFile open() throws IOException {
        return SealedFile.open(storage, lock -> vaultKey);
    }

    private static byte[] load(SealedFile from, Content content) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        from.load(content, out);
        return out.toByteArray();
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] randomBytes(int size) {
        final byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
