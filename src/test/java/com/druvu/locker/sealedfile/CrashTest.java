package com.druvu.locker.sealedfile;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.testng.annotations.Test;

/**
 * The promise of a save: whole or not at all, wherever a crash stops it, and whatever the disk made of the last writes.
 * Every change of a vault is contents stored and then one save, so this covers all of them.
 */
public class CrashTest {

    /** What was in the file when a save had returned, after that many steps of the storage. */
    private record Saved(int steps, String index, Map<Content, String> contents) {}

    private final SealingKey vaultKey = SealingKey.random();
    private final PasswordLock passwordLock = PasswordLock.create("correct horse battery".toCharArray(), vaultKey);

    @Test
    public void aCrashAtAnyPointLeavesTheSaveBeforeOrTheOneAfter() throws IOException {
        final RecordingStorage storage = new RecordingStorage();
        final List<Saved> saves = writeSomeSaves(storage);

        int disks = 0;
        for (int save = 0; save < saves.size() - 1; save++) {
            final Saved before = saves.get(save);
            final Saved after = saves.get(save + 1);
            for (int step = before.steps(); step < after.steps(); step++) {
                // A save that has returned is safe: only once the next one has begun may the disk show either.
                final List<Saved> allowed = step == before.steps() ? List.of(before) : List.of(before, after);
                for (MemoryStorage disk : storage.disksAfterACrashAt(step)) {
                    assertOpensAsOneOf(allowed, disk);
                    disks++;
                }
            }
        }
        assertThat(disks).isGreaterThan(400); // the test looks at something
    }

    /** Saves with no, one, two and three new contents, twice, so that each header has its turn with each. */
    private List<Saved> writeSomeSaves(RecordingStorage storage) throws IOException {
        final SealedFile file = SealedFile.create(storage, passwordLock, vaultKey, bytes("save 0"));
        final Map<Content, String> contents = new LinkedHashMap<>();
        final List<Saved> saves = new ArrayList<>();
        saves.add(new Saved(storage.steps(), "save 0", Map.of()));
        for (int save = 1; save <= 9; save++) {
            for (int i = 0; i < save % 4; i++) {
                final String text = "content " + i + " of save " + save;
                contents.put(file.store(new ByteArrayInputStream(bytes(text))), text);
            }
            file.save(bytes("save " + save));
            saves.add(new Saved(storage.steps(), "save " + save, Map.copyOf(contents)));
        }
        return saves;
    }

    private void assertOpensAsOneOf(List<Saved> allowed, MemoryStorage disk) throws IOException {
        final SealedFile opened = open(disk);
        final String index = text(opened.index());
        final Saved found = allowed.stream()
                .filter(saved -> saved.index().equals(index))
                .findFirst()
                .orElseThrow(() -> new AssertionError(index + " is not one of " + allowed));
        assertThat(opened.isOlderSave()).isFalse(); // a crash is no damage to tell the user about
        for (Map.Entry<Content, String> content : found.contents().entrySet()) {
            assertThat(load(opened, content.getKey())).isEqualTo(content.getValue());
        }

        opened.save(bytes("life goes on"));
        assertThat(text(open(disk).index())).isEqualTo("life goes on");
    }

    /** The next save after a failed one must not touch the last good header, or a crash now would cost everything. */
    @Test
    public void aFullDiskCostsOnlyThatSaveEvenWithACrashInTheNextOne() throws IOException {
        assertOnlyThatSaveIsLost(file -> {});
    }

    /** Cutting off what the failed save left must not take away an index that a header may point to already. */
    @Test
    public void droppingWhatAFailedSaveLeftCostsNothingMore() throws IOException {
        assertOnlyThatSaveIsLost(SealedFile::dropUnsaved);
    }

    private void assertOnlyThatSaveIsLost(Consumer<SealedFile> afterTheFailure) throws IOException {
        int step = 0;
        while (failsAt(step, afterTheFailure)) {
            step++;
        }
        assertThat(step).as("content, index, flush, header, flush").isEqualTo(5);
    }

    /** Lets a save fail at that step and the next one crash anywhere; false when the save has fewer steps. */
    private boolean failsAt(int step, Consumer<SealedFile> afterTheFailure) throws IOException {
        final RecordingStorage storage = new RecordingStorage();
        final SealedFile file = SealedFile.create(storage, passwordLock, vaultKey, bytes("first"));
        file.save(bytes("before"));
        storage.fullAfter(step);
        try {
            file.store(new ByteArrayInputStream(bytes("a content")));
            file.save(bytes("failed"));
            return false;
        } catch (IOException full) {
            assertThat(full).hasMessage("No space left on device");
        }
        assertThat(text(file.index())).isEqualTo("before");

        storage.hasRoomAgain();
        final int retry = storage.steps();
        afterTheFailure.accept(file);
        file.save(bytes("after"));

        for (int crash = retry; crash < storage.steps(); crash++) {
            for (MemoryStorage disk : storage.disksAfterACrashAt(crash)) {
                final SealedFile opened = open(disk);
                assertThat(text(opened.index())).isIn("before", "failed", "after");
                assertThat(opened.isOlderSave()).isFalse(); // no header points to something that is gone
            }
        }
        assertThat(text(open(storage).index())).isEqualTo("after");
        assertThat(open(storage).isOlderSave()).isFalse();
        return true;
    }

    private SealedFile open(Storage storage) throws IOException {
        return SealedFile.open(storage, lock -> vaultKey); // without the password, which takes its time by design
    }

    private static String load(SealedFile file, Content content) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        file.load(content, out);
        return text(out.toByteArray());
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
