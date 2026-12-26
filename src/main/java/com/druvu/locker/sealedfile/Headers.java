package com.druvu.locker.sealedfile;

import java.io.EOFException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The two headers at the start of the file. The saves write them in turn, so a crash while one is written always leaves
 * the other, which belongs to the save before.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class Headers {

    static final int COUNT = 2;

    /** The size of both together. */
    static final int SIZE = COUNT * Header.SIZE;

    private final Storage storage;

    Headers(Storage storage) {
        this.storage = storage;
    }

    /** Makes room for the headers in an empty file. */
    void reserve() throws IOException {
        storage.append(new byte[SIZE]);
    }

    /** Writes over the older header, and returns when the new one is on the disk. */
    void write(long saveNumber, byte[] header) throws IOException {
        storage.overwrite(saveNumber % COUNT * Header.SIZE, header);
        storage.flush();
    }

    /**
     * The header of the newest save, and after it the other one if it is whole.
     *
     * @throws DamagedVaultException when neither is
     * @throws UnsupportedVaultException when one asks for something this version cannot do
     */
    List<Header> read() throws IOException {
        final List<Header> whole = new ArrayList<>();
        DamagedVaultException damage = new DamagedVaultException("This is not a vault");
        for (int i = 0; i < COUNT; i++) {
            try {
                whole.add(Header.read(storage.read((long) i * Header.SIZE, Header.SIZE)));
            } catch (DamagedVaultException damaged) {
                damage = damaged;
            } catch (EOFException tooShort) {
                damage = new DamagedVaultException("This is not a vault", tooShort);
            }
        }
        if (whole.isEmpty()) {
            throw damage;
        }
        whole.sort(Comparator.comparingLong(Header::saveNumber).reversed());
        return whole;
    }
}
