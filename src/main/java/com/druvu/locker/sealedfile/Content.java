package com.druvu.locker.sealedfile;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.UUID;

/**
 * Some bytes stored in a {@link SealedFile}, such as one version of a file. Where they are is known only to the sealed
 * file: a caller keeps the content in its index, and hands it back to read the bytes.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class Content {

    private final UUID id;
    private final long position;
    private final long size;

    Content(UUID id, long position, long size) {
        this.id = id;
        this.position = position;
        this.size = size;
    }

    /** Never used twice, so that the chunks of two contents cannot be mixed. */
    UUID id() {
        return id;
    }

    /** The first byte of the first sealed chunk. */
    long position() {
        return position;
    }

    /** How many bytes were stored. */
    public long size() {
        return size;
    }

    /** The same bytes at another place. */
    Content movedTo(long newPosition) {
        return new Content(id, newPosition, size);
    }

    public void saveTo(DataOutput index) throws IOException {
        index.writeLong(id.getMostSignificantBits());
        index.writeLong(id.getLeastSignificantBits());
        index.writeLong(position);
        index.writeLong(size);
    }

    public static Content readFrom(DataInput index) throws IOException {
        return new Content(new UUID(index.readLong(), index.readLong()), index.readLong(), index.readLong());
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Content content && id.equals(content.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return size + " bytes at " + position;
    }
}
