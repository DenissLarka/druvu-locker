package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.locker.TestFolder;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.Arrays;
import org.testng.annotations.Test;

/**
 * A 3 GB file goes in and out with little memory. By hand, as it writes 3 GB: {@code mvn test -Dtest=LargeFileIT
 * -DargLine=-Xmx256m}.
 */
public class LargeFileIT {

    private static final long SIZE = 3L << 30;
    private static final char[] PASSWORD = "correct horse battery".toCharArray();

    @Test
    public void aFileLargerThanTheMemoryGoesInAndOut() throws IOException {
        assertThat(Runtime.getRuntime().maxMemory()).as("run it with -Xmx256m").isLessThanOrEqualTo(256L << 20);
        try (TestFolder disk = TestFolder.create()) {
            final Path location = disk.path().resolve("vault.locker");
            final Content content;
            try (SealedFile file = SealedFile.create(location, PASSWORD, new byte[0])) {
                content = file.store(new Numbers());
                file.save(new byte[] {1});
            }

            final Check check = new Check();
            try (SealedFile file = SealedFile.open(location, PASSWORD)) {
                file.load(content, check);
            }

            assertThat(content.size()).isEqualTo(SIZE);
            assertThat(check.position).isEqualTo(SIZE);
        }
    }

    /** The bytes at a position: the number of its 4 KB block, so a block in the wrong place shows. */
    private static void fill(byte[] block, long position) {
        Arrays.fill(block, (byte) ((position >>> 12) * 31 >>> 3));
    }

    private static final class Numbers extends InputStream {
        private long position;

        @Override
        public int read() {
            throw new UnsupportedOperationException("read in blocks");
        }

        @Override
        public int read(byte[] target, int offset, int length) {
            if (position == SIZE) {
                return -1;
            }
            final int count = (int) Math.min(length, 4096 - position % 4096);
            final byte[] block = new byte[count];
            fill(block, position);
            System.arraycopy(block, 0, target, offset, count);
            position += count;
            return count;
        }
    }

    private static final class Check extends OutputStream {
        private long position;

        @Override
        public void write(int one) {
            throw new UnsupportedOperationException("write in blocks");
        }

        @Override
        public void write(byte[] bytes) {
            final byte[] expected = new byte[4096];
            for (int start = 0; start < bytes.length; start += expected.length) {
                fill(expected, position);
                assertThat(Arrays.equals(bytes, start, start + expected.length, expected, 0, expected.length))
                        .isTrue();
                position += expected.length;
            }
        }
    }
}
