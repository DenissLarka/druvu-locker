package com.druvu.locker.vault;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Counts the bytes of one copy as they pass, and tells its monitor.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class CopyProgress {

    private final CopyMonitor monitor;
    private final long total;
    private long copied;
    private int toldPercent = -1;

    /** @param total how many bytes to expect; a file that grew meanwhile does no harm */
    CopyProgress(CopyMonitor monitor, long total) {
        this.monitor = monitor;
        this.total = total;
    }

    InputStream counted(InputStream source) {
        return new FilterInputStream(source) {
            @Override
            public int read() throws IOException {
                final int one = super.read();
                count(one < 0 ? 0 : 1);
                return one;
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                final int read = super.read(bytes, offset, length);
                count(Math.max(read, 0));
                return read;
            }
        };
    }

    OutputStream counted(OutputStream target) {
        return new FilterOutputStream(target) {
            @Override
            public void write(int one) throws IOException {
                count(1);
                out.write(one);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                count(length);
                out.write(bytes, offset, length);
            }
        };
    }

    void checkCancelled() throws CopyCancelledException {
        if (monitor.isCancelled()) {
            throw new CopyCancelledException();
        }
    }

    private void count(int bytes) throws CopyCancelledException {
        checkCancelled();
        copied += bytes;
        final int percent = total == 0 ? 100 : (int) Math.min(100, copied * 100 / total);
        if (percent != toldPercent) { // a copy of some GB would tell it a hundred thousand times
            toldPercent = percent;
            monitor.progress(percent / 100.0);
        }
    }
}
