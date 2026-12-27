package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.Content;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An index as bytes. A folder is the number of its entries, then the entries; each has its kind, its id and its name,
 * and then what is in it: a folder again, or the dates and the content of a file.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class IndexFormat {

    private static final int FOLDER = 1;
    private static final int FILE = 2;

    private IndexFormat() {}

    static byte[] write(Index index) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            writeInside(index, index.root(), out);
        }
        return bytes.toByteArray();
    }

    private static void writeInside(Index index, VaultFolder folder, DataOutputStream out) throws IOException {
        final List<Entry> entries = index.inside(folder);
        out.writeInt(entries.size());
        for (Entry entry : entries) {
            out.writeByte(entry instanceof VaultFolder ? FOLDER : FILE);
            out.writeLong(entry.id().getMostSignificantBits());
            out.writeLong(entry.id().getLeastSignificantBits());
            final byte[] name = entry.name().getBytes(StandardCharsets.UTF_8);
            out.writeShort(name.length);
            out.write(name);
            switch (entry) {
                case VaultFolder inner -> writeInside(index, inner, out);
                case VaultFile file -> {
                    out.writeLong(file.added().toEpochMilli());
                    out.writeLong(file.changed().toEpochMilli());
                    file.content().saveTo(out);
                }
            }
        }
    }

    /**
     * Reads what {@link #write} wrote. A name that should not be there, or is there twice, is made usable: refusing it
     * would lock the user out of everything else.
     */
    static Index read(byte[] bytes) throws IOException {
        final IndexDraft index = new IndexDraft();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            readInside(index, index.root(), in);
        }
        return index;
    }

    private static void readInside(IndexDraft index, VaultFolder folder, DataInputStream in) throws IOException {
        for (int left = in.readInt(); left > 0; left--) {
            final int kind = in.readByte();
            final UUID id = new UUID(in.readLong(), in.readLong());
            final String saved = new String(in.readNBytes(in.readUnsignedShort()), StandardCharsets.UTF_8);
            final String name = index.freeName(folder, Names.usable(saved));
            switch (kind) {
                case FOLDER -> {
                    final VaultFolder inner = new VaultFolder(id, name);
                    index.add(folder, inner);
                    readInside(index, inner, in);
                }
                case FILE -> {
                    final Instant added = Instant.ofEpochMilli(in.readLong());
                    final Instant changed = Instant.ofEpochMilli(in.readLong());
                    index.add(folder, new VaultFile(id, name, added, changed, Content.readFrom(in)));
                }
                default -> throw new IOException("The vault was made by a newer version of this app");
            }
        }
    }
}
