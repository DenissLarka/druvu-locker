package com.druvu.locker.vault;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Looks at what an import would bring in, and copies nothing.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class ImportPlanner implements DiskWalk.Visitor<ImportPlanner.Place> {

    /**
     * Where something would go.
     *
     * @param path below the folder of the import, with a "/" at its end
     * @param folder empty when the import makes this folder, so that no name in it can be taken
     */
    record Place(String path, Optional<VaultFolder> folder) {}

    private final Index index;
    private final List<TakenName> takenNames = new ArrayList<>();
    private final List<String> changedNames = new ArrayList<>();
    private int files;
    private long bytes;

    ImportPlanner(Index index) {
        this.index = index;
    }

    ImportPlan plan(DiskWalk walk, List<Path> sources, VaultFolder folder) throws IOException {
        for (Path source : sources) {
            walk.walk(source, new Place("", Optional.of(folder)), this);
        }
        return new ImportPlan(folder, sources, files, bytes, takenNames, changedNames);
    }

    @Override
    public Place folder(Path source, String name, Place parent) throws NoSuchFileException {
        noteIfChanged(source, name);
        final Optional<VaultFolder> existing =
                find(parent, name).filter(VaultFolder.class::isInstance).map(VaultFolder.class::cast);
        return new Place(parent.path() + name + "/", existing);
    }

    @Override
    public void file(Path source, String name, BasicFileAttributes attributes, Place parent)
            throws NoSuchFileException {
        noteIfChanged(source, name);
        files++;
        bytes += attributes.size();
        if (find(parent, name).filter(VaultFile.class::isInstance).isPresent()) {
            final String numbered = index.freeName(parent.folder().orElseThrow(), name);
            takenNames.add(new TakenName(parent.path() + name, numbered));
        }
    }

    private void noteIfChanged(Path source, String name) {
        if (!Names.isWritten(source, name)) {
            changedNames.add(name);
        }
    }

    private Optional<Entry> find(Place place, String name) throws NoSuchFileException {
        return place.folder().isPresent() ? index.find(place.folder().get(), name) : Optional.empty();
    }
}
