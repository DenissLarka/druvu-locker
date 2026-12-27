package com.druvu.locker.vault;

import java.nio.file.Path;
import java.util.List;

/**
 * What an export would do, as the disk and the vault are now. {@link Vault#planExport} makes it.
 *
 * @param entry the file or the folder that goes out
 * @param directory the folder on the disk that it goes to
 * @param takenNames the name of the entry when it is taken there, otherwise empty: the user decides what happens
 * @param canReplace whether what is there is a file that this one may take the place of
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record ExportPlan(Entry entry, Path directory, List<TakenName> takenNames, boolean canReplace) {

    public ExportPlan {
        takenNames = List.copyOf(takenNames);
    }
}
