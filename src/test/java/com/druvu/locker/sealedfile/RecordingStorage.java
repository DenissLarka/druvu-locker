package com.druvu.locker.sealedfile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Remembers every write and flush, and shows what a crash after any of them could leave on the disk. What was written
 * before the last flush is there. Of what came after it, each write may be there, be missing, or be there in half: a
 * disk keeps no order between two flushes.
 *
 * <p>It can also run full: from a given step on, half of a write arrives and the rest is refused.
 */
final class RecordingStorage extends MemoryStorage {

    private sealed interface Step {}

    /** What changes the bytes, and what a crash may lose. */
    private sealed interface Change extends Step {
        void applyTo(MemoryStorage disk);
    }

    private record Write(long position, byte[] bytes) implements Change {
        @Override
        public void applyTo(MemoryStorage disk) {
            disk.put(position, bytes);
        }

        private Write firstHalf() {
            return new Write(position, Arrays.copyOf(bytes, bytes.length / 2));
        }

        private Write lastHalf() {
            final int half = bytes.length / 2;
            return new Write(position + half, Arrays.copyOfRange(bytes, half, bytes.length));
        }
    }

    private record Cut(long size) implements Change {
        @Override
        public void applyTo(MemoryStorage disk) {
            disk.cutTo(size);
        }
    }

    private record Flush() implements Step {}

    private final List<Step> steps = new ArrayList<>();
    private int stepsUntilFull = Integer.MAX_VALUE;

    void fullAfter(int moreSteps) {
        stepsUntilFull = moreSteps;
    }

    void hasRoomAgain() {
        stepsUntilFull = Integer.MAX_VALUE;
    }

    @Override
    void write(long position, byte[] written) throws IOException {
        final Write write = new Write(position, written.clone());
        final Write arrived = stepsUntilFull == 0 ? write.firstHalf() : write;
        steps.add(arrived);
        put(position, arrived.bytes());
        countDown();
    }

    @Override
    public void flush() throws IOException {
        countDown();
        steps.add(new Flush());
    }

    @Override
    public void cutTo(long size) {
        steps.add(new Cut(size)); // works on a full disk too
        super.cutTo(size);
    }

    private void countDown() throws IOException {
        if (stepsUntilFull == 0) {
            throw new IOException("No space left on device");
        }
        stepsUntilFull--;
    }

    int steps() {
        return steps.size();
    }

    List<MemoryStorage> disksAfterACrashAt(int step) {
        final List<Step> done = steps.subList(0, step);
        final int flushed = done.lastIndexOf(new Flush()) + 1;
        final List<Change> safe = changes(done.subList(0, flushed));
        final List<Change> open = changes(done.subList(flushed, step));

        final List<MemoryStorage> disks = new ArrayList<>();
        for (int choice = 0; choice < 1 << open.size(); choice++) {
            final List<Change> arrived = new ArrayList<>();
            for (int i = 0; i < open.size(); i++) {
                if ((choice >> i & 1) == 1) {
                    arrived.add(open.get(i));
                }
            }
            disks.add(disk(safe, arrived));
            for (int i = 0; i < arrived.size(); i++) {
                if (arrived.get(i) instanceof Write torn) {
                    arrived.set(i, torn.firstHalf());
                    disks.add(disk(safe, arrived));
                    arrived.set(i, torn.lastHalf());
                    disks.add(disk(safe, arrived));
                    arrived.set(i, torn);
                }
            }
        }
        return disks;
    }

    private static List<Change> changes(List<Step> steps) {
        return steps.stream()
                .filter(Change.class::isInstance)
                .map(Change.class::cast)
                .toList();
    }

    private static MemoryStorage disk(List<Change> safe, List<Change> arrived) {
        final MemoryStorage disk = new MemoryStorage();
        safe.forEach(change -> change.applyTo(disk));
        arrived.forEach(change -> change.applyTo(disk));
        return disk;
    }
}
