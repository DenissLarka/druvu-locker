package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.Content;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.Optional;

/**
 * What is in the vault, and in which folder. It never changes, so any thread may read it while the next one is made: a
 * change is made on a {@link #draft()}, which takes the place of this index once it is saved.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
interface Index {

    /** The top level: the folder that holds everything. */
    VaultFolder root();

    /** What is in the folder, sorted by name. */
    List<Entry> inside(VaultFolder folder) throws NoSuchFileException;

    Optional<Entry> find(VaultFolder folder, String name) throws NoSuchFileException;

    /** The name itself, or a numbered one when it is taken in the folder: "report (2).pdf". */
    String freeName(VaultFolder folder, String name) throws NoSuchFileException;

    /** The entry as it is now: the caller may hold one from before a change. */
    Entry current(Entry entry) throws NoSuchFileException;

    /** The contents of all files. */
    List<Content> contents();

    /** A copy to make changes on. */
    IndexDraft draft();
}
