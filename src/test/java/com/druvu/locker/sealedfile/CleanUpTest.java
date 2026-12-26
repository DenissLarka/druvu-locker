package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.locker.TestFolder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Random;
import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the clean-up of a file on the disk: what stays is whole, and a failed one changes nothing. */
public class CleanUpTest {

    private static final char[] PASSWORD = "correct horse battery".toCharArray();
    private static final Random RANDOM = new Random(42);

    private TestFolder disk;
    private Path location;
    private SealedFile file;
    private byte[] keptBytes;
    private Content kept;
    private Content dropped;

    @BeforeMethod
    public void fill() throws IOException {
        disk = TestFolder.create();
        location = disk.path().resolve("vault.locker");
        file = SealedFile.create(location, PASSWORD, new byte[0]);
        keptBytes = new byte[2 * Contents.CHUNK_SIZE + 5];
        RANDOM.nextBytes(keptBytes);
        dropped = file.store(new ByteArrayInputStream(new byte[300_000]));
        kept = file.store(new ByteArrayInputStream(keptBytes));
        file.save(new byte[] {1});
    }

    @AfterMethod(alwaysRun = true)
    public void cleanUp() throws IOException {
        file.close();
        disk.close();
    }

    @Test
    public void onlyWhatIsKeptTakesSpaceAfterwards() throws IOException {
        assertThat(file.deadSpace(List.of(kept, dropped))).isLessThan(100); // the first, empty index
        assertThat(file.deadSpace(List.of(kept))).isGreaterThan(300_000);

        final Content moved = keepOne();

        assertThat(file.deadSpace(List.of(moved))).isZero();
        assertThat(file.size()).isEqualTo(Files.size(location)).isLessThan(keptBytes.length + 10_000L);
        assertThat(load(moved)).isEqualTo(keptBytes);
    }

    @Test
    public void theFileOpensAndGoesOnAsBefore() throws IOException {
        final Content moved = keepOne();
        file.save(new byte[] {3});
        file.close();
        file = SealedFile.open(location, PASSWORD);

        assertThat(file.index()).containsExactly(3);
        assertThat(load(moved)).isEqualTo(keptBytes);
        assertThat(file.isOlderSave()).isFalse();
    }

    @Test
    public void aFailedCleanUpChangesNothing() throws IOException {
        final long size = file.size();

        assertThatThrownBy(() -> file.cleanUp(copier -> {
                    copier.copy(kept);
                    throw new IOException("No space left on device");
                }))
                .hasMessage("No space left on device");

        assertThat(TestFolder.tree(disk.path())).containsExactly("vault.locker");
        assertThat(file.size()).isEqualTo(size);
        assertThat(file.index()).containsExactly(1);
        file.save(new byte[] {2});
        assertThat(load(kept)).isEqualTo(keptBytes);
    }

    @Test
    public void whatACrashHasLeftBehindIsRemovedAtTheNextOpen() throws IOException {
        file.close();
        disk.file(".vault.locker.new", "half of a clean-up");

        file = SealedFile.open(location, PASSWORD);

        assertThat(TestFolder.tree(disk.path())).containsExactly("vault.locker");
    }

    @Test
    public void aLinkToTheVaultStaysALink() throws IOException {
        file.close();
        final Path real = Files.move(location, disk.folder("synced").resolve("real.locker"));
        Files.createSymbolicLink(location, real);
        file = SealedFile.open(location, PASSWORD);
        final long before = Files.size(real);

        final Content moved = keepOne();

        assertThat(location).isSymbolicLink();
        assertThat(Files.size(real)).isLessThan(before);
        assertThat(load(moved)).isEqualTo(keptBytes);
    }

    @Test
    public void aPrivateFileStaysPrivate() throws IOException {
        if (!Files.getFileStore(location).supportsFileAttributeView("posix")) {
            throw new SkipException("Windows has no such permissions");
        }
        Files.setPosixFilePermissions(location, PosixFilePermissions.fromString("rw-------"));

        keepOne();

        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(location)))
                .isEqualTo("rw-------");
    }

    @Test
    public void theVaultStaysHeldByThisApp() throws IOException {
        keepOne();

        assertThatThrownBy(() -> SealedFile.open(location, PASSWORD)).hasMessageContaining("already open");
    }

    private Content keepOne() throws IOException {
        final Content[] moved = new Content[1];
        file.cleanUp(copier -> {
            moved[0] = copier.copy(kept);
            return new byte[] {2};
        });
        return moved[0];
    }

    private byte[] load(Content content) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        file.load(content, out);
        return out.toByteArray();
    }
}
