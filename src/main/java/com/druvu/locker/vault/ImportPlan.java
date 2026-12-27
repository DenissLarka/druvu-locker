package com.druvu.locker.vault;

import java.nio.file.Path;
import java.util.List;

/**
 * What an import would bring in, as the disk and the vault are now. {@link Vault#planImport} makes it.
 *
 * @param folder the folder of the vault that it goes to
 * @param sources the files and folders on the disk
 * @param files how many files there are, the ones inside folders too
 * @param bytes how much they hold together
 * @param takenNames the files whose name is taken: the user decides what happens to them
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record ImportPlan(VaultFolder folder, List<Path> sources, int files, long bytes, List<TakenName> takenNames) {

    public ImportPlan {
        sources = List.copyOf(sources);
        takenNames = List.copyOf(takenNames);
    }
}
