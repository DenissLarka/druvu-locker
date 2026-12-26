package com.druvu.locker.vault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The folder tree: what is in the vault, under which name, and where its bytes are.
 *
 * <p>An index that was saved is never changed again. A change is made on a {@link #copy()}, which takes its place when
 * it is safely in the file; when the save fails, the copy is thrown away and nothing has happened.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Index {

    /** The id of the folder that holds everything. It is not an entry itself. */
    static final UUID ROOT = new UUID(0, 0);

    private static final int FOLDER = 1;
    private static final int FILE = 2;

    private final Map<UUID, Entry> entries = new HashMap<>();
    /** For every folder, its entries by {@link Names#key}, sorted. */
    private final Map<UUID, Map<String, Entry>> folders = new HashMap<>();

    Index() {
        folders.put(ROOT, new TreeMap<>());
    }

    Index copy() {
        final Index copy = new Index();
        copy.entries.putAll(entries);
        folders.forEach((folder, inside) -> copy.folders.put(folder, new TreeMap<>(inside)));
        return copy;
    }

    /** What is in the folder, sorted by name. */
    List<Entry> inside(UUID folder) throws NoSuchFileException {
        return List.copyOf(folder(folder).values());
    }

    Entry get(UUID id) throws NoSuchFileException {
        final Entry entry = entries.get(id);
        if (entry == null) {
            throw new NoSuchFileException(id.toString(), null, "It is not in the vault any more");
        }
        return entry;
    }

    Optional<Entry> named(UUID folder, String name) throws NoSuchFileException {
        return Optional.ofNullable(folder(folder).get(Names.key(name)));
    }

    /** The name itself, or the first free one of "name (2)", "name (3)" … */
    String freeName(UUID folder, String name) throws NoSuchFileException {
        String free = name;
        for (int number = 2; named(folder, free).isPresent(); number++) {
            free = Names.numbered(name, number);
        }
        return free;
    }

    void add(Entry entry) throws IOException {
        if (named(entry.folder(), entry.name()).isPresent()) {
            throw new FileAlreadyExistsException(entry.name(), null, "The name is taken in this folder");
        }
        entries.put(entry.id(), entry);
        folder(entry.folder()).put(Names.key(entry.name()), entry);
        if (entry instanceof VaultFolder) {
            folders.putIfAbsent(entry.id(), new TreeMap<>());
        }
    }

    /**
     * Puts the entry in the place of the one with its id: under another name, in another folder, with other content.
     */
    void replace(Entry changed) throws IOException {
        for (UUID above = changed.folder();
                !above.equals(ROOT);
                above = get(above).folder()) {
            if (above.equals(changed.id())) {
                throw new IllegalArgumentException("A folder cannot be moved into itself");
            }
        }
        final Entry before = get(changed.id());
        folder(before.folder()).remove(Names.key(before.name()));
        add(changed);
    }

    /** Removes a file, or a folder with everything in it. */
    void remove(UUID id) throws NoSuchFileException {
        final Entry entry = get(id);
        if (entry instanceof VaultFolder) {
            for (Entry inside : inside(id)) {
                remove(inside.id());
            }
            folders.remove(id);
        }
        folder(entry.folder()).remove(Names.key(entry.name()));
        entries.remove(id);
    }

    private Map<String, Entry> folder(UUID id) throws NoSuchFileException {
        final Map<String, Entry> inside = folders.get(id);
        if (inside == null) {
            throw new NoSuchFileException(id.toString(), null, "The folder is not in the vault any more");
        }
        return inside;
    }

    byte[] toBytes() throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(entries.size());
            write(ROOT, out);
        }
        return bytes.toByteArray();
    }

    /** A folder comes before what is in it, so that reading can add one entry after the other. */
    private void write(UUID folder, DataOutputStream out) throws IOException {
        for (Entry entry : inside(folder)) {
            out.writeByte(entry instanceof VaultFolder ? FOLDER : FILE);
            writeId(entry.id(), out);
            writeId(entry.folder(), out);
            final byte[] name = entry.name().getBytes(StandardCharsets.UTF_8);
            out.writeShort(name.length);
            out.write(name);
            switch (entry) {
                case VaultFolder inner -> write(inner.id(), out);
                case VaultFile file -> {
                    out.writeLong(file.added().toEpochMilli());
                    out.writeLong(file.changed().toEpochMilli());
                    writeId(file.content().id(), out);
                    out.writeLong(file.content().position());
                    out.writeLong(file.content().size());
                }
            }
        }
    }

    static Index fromBytes(byte[] bytes) throws IOException {
        final Index index = new Index();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            for (int left = in.readInt(); left > 0; left--) {
                index.add(readEntry(in));
            }
        }
        return index;
    }

    private static Entry readEntry(DataInputStream in) throws IOException {
        final int kind = in.readByte();
        final UUID id = readId(in);
        final UUID folder = readId(in);
        final String name = new String(in.readNBytes(in.readUnsignedShort()), StandardCharsets.UTF_8);
        if (kind == FOLDER) {
            return new VaultFolder(id, folder, name);
        }
        final Instant added = Instant.ofEpochMilli(in.readLong());
        final Instant changed = Instant.ofEpochMilli(in.readLong());
        return new VaultFile(id, folder, name, added, changed, new Content(readId(in), in.readLong(), in.readLong()));
    }

    private static void writeId(UUID id, DataOutputStream out) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readId(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
