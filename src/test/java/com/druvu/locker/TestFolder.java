package com.druvu.locker;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** A temporary folder for one test, and short ways to fill it and to look into it. */
public record TestFolder(Path path) implements AutoCloseable {

    public static TestFolder create() throws IOException {
        return new TestFolder(Files.createTempDirectory("locker-test"));
    }

    public Path file(String name, String text) throws IOException {
        final Path file = path.resolve(name);
        Files.createDirectories(Objects.requireNonNull(file.getParent()));
        return Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    public Path folder(String name) throws IOException {
        return Files.createDirectories(path.resolve(name));
    }

    /** Everything below the folder, as sorted relative paths. */
    public static List<String> tree(Path folder) throws IOException {
        try (Stream<Path> all = Files.walk(folder)) {
            return all.filter(it -> !it.equals(folder))
                    .map(it -> folder.relativize(it).toString().replace('\\', '/'))
                    .sorted()
                    .toList();
        }
    }

    @Override
    public void close() throws IOException {
        try (Stream<Path> all = Files.walk(path)) {
            for (Path each : all.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(each);
            }
        }
    }
}
