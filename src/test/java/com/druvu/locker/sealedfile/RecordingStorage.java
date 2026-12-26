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

    private record Write(long position, byte[] bytes) implements Step {
        private Write firstHalf() {
            return new Write(position, Arrays.copyOf(bytes, bytes.length / 2));
        }

        private Write lastHalf() {
            final int half = bytes.length / 2;
            return new Write(position + half, Arrays.copyOfRange(bytes, half, bytes.length));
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
        final List<Write> safe = writes(done.subList(0, flushed));
        final List<Write> open = writes(done.subList(flushed, step));

        final List<MemoryStorage> disks = new ArrayList<>();
        for (int choice = 0; choice < 1 << open.size(); choice++) {
            final List<Write> arrived = new ArrayList<>();
            for (int i = 0; i < open.size(); i++) {
                if ((choice >> i & 1) == 1) {
                    arrived.add(open.get(i));
                }
            }
            disks.add(disk(safe, arrived));
            for (int i = 0; i < arrived.size(); i++) {
                final Write torn = arrived.get(i);
                arrived.set(i, torn.firstHalf());
                disks.add(disk(safe, arrived));
                arrived.set(i, torn.lastHalf());
                disks.add(disk(safe, arrived));
                arrived.set(i, torn);
            }
        }
        return disks;
    }

    private static List<Write> writes(List<Step> steps) {
        return steps.stream()
                .filter(Write.class::isInstance)
                .map(Write.class::cast)
                .toList();
    }

    private static MemoryStorage disk(List<Write> safe, List<Write> arrived) {
        final MemoryStorage disk = new MemoryStorage();
        safe.forEach(write -> disk.put(write.position(), write.bytes()));
        arrived.forEach(write -> disk.put(write.position(), write.bytes()));
        return disk;
    }
}
