package com.druvu.locker.vault;

import com.druvu.locker.sealedfile.CleanUp;
import com.druvu.locker.sealedfile.Content;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

/**
 * An index that is being changed. It keeps the rules of the tree: a name is taken once per folder, and no folder is
 * inside itself.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class IndexDraft implements Index {

    private static final VaultFolder ROOT = new VaultFolder(new UUID(0, 0), "vault");

    /** An entry at its place in the tree. */
    private static final class Node {
        private Entry entry;
        private Node folder;
        /** By {@link Names#key}; always empty for a file. */
        private final SortedMap<String, Node> inside = new TreeMap<>();

        private Node(Entry entry) {
            this.entry = entry;
        }

        private void put(Node child) {
            child.folder = this;
            inside.put(Names.key(child.entry.name()), child);
        }

        private void takeOut() {
            folder.inside.remove(Names.key(entry.name()));
        }
    }

    private final Map<UUID, Node> nodes = new HashMap<>();

    IndexDraft() {
        nodes.put(ROOT.id(), new Node(ROOT));
    }

    @Override
    public VaultFolder root() {
        return ROOT;
    }

    @Override
    public List<Entry> inside(VaultFolder folder) throws NoSuchFileException {
        return node(folder).inside.values().stream().map(node -> node.entry).toList();
    }

    @Override
    public Optional<Entry> find(VaultFolder folder, String name) throws NoSuchFileException {
        return Optional.ofNullable(node(folder).inside.get(Names.key(name))).map(node -> node.entry);
    }

    @Override
    public Entry current(Entry entry) throws NoSuchFileException {
        return node(entry).entry;
    }

    @Override
    public List<Content> contents() {
        return nodes.values().stream()
                .map(node -> node.entry)
                .filter(VaultFile.class::isInstance)
                .map(file -> ((VaultFile) file).content())
                .toList();
    }

    @Override
    public IndexDraft draft() {
        final IndexDraft copy = new IndexDraft();
        copy.copyInside(nodes.get(ROOT.id()));
        return copy;
    }

    private void copyInside(Node folder) {
        final Node target = nodes.get(folder.entry.id());
        for (Node child : folder.inside.values()) {
            put(target, child.entry);
            copyInside(child);
        }
    }

    /** The name itself, or the first free one of "name (2)", "name (3)" and so on. */
    String freeName(VaultFolder folder, String name) throws NoSuchFileException {
        String free = name;
        for (int number = 2; find(folder, free).isPresent(); number++) {
            free = Names.numbered(name, number);
        }
        return free;
    }

    /** @throws FileAlreadyExistsException when the name is taken in the folder */
    void add(VaultFolder folder, Entry entry) throws FileAlreadyExistsException, NoSuchFileException {
        final Node target = node(folder);
        checkFree(target, entry.name());
        put(target, entry);
    }

    /**
     * Puts the entry in the place of the one with its id: another name, another content.
     *
     * @throws FileAlreadyExistsException when another entry in the folder has its name
     */
    void replace(Entry entry) throws FileAlreadyExistsException, NoSuchFileException {
        final Node node = nodeBelowRoot(entry);
        node.takeOut();
        checkFree(node.folder, entry.name());
        node.entry = entry;
        node.folder.put(node);
    }

    /** @throws FileAlreadyExistsException when the name is taken in the other folder */
    void move(Entry entry, VaultFolder folder) throws FileAlreadyExistsException, NoSuchFileException {
        final Node node = nodeBelowRoot(entry);
        final Node target = node(folder);
        for (Node above = target; above != null; above = above.folder) {
            if (above == node) {
                throw new IllegalArgumentException("A folder cannot be moved into itself");
            }
        }
        node.takeOut();
        checkFree(target, node.entry.name());
        target.put(node);
    }

    /** Moves the content of every file to the place the copier gives it. */
    void moveContents(CleanUp.Copier copier) throws IOException {
        for (Node node : nodes.values()) {
            if (node.entry instanceof VaultFile file) {
                node.entry = file.withContent(copier.copy(file.content()));
            }
        }
    }

    /** Removes a file, or a folder with everything in it. */
    void remove(Entry entry) throws NoSuchFileException {
        final Node node = nodeBelowRoot(entry);
        node.takeOut();
        forget(node);
    }

    private void forget(Node node) {
        nodes.remove(node.entry.id());
        node.inside.values().forEach(this::forget);
    }

    private void put(Node folder, Entry entry) {
        final Node node = new Node(entry);
        folder.put(node);
        nodes.put(entry.id(), node);
    }

    private static void checkFree(Node folder, String name) throws FileAlreadyExistsException {
        if (folder.inside.containsKey(Names.key(name))) {
            throw new FileAlreadyExistsException(name, null, "The name is taken in this folder");
        }
    }

    private Node nodeBelowRoot(Entry entry) throws NoSuchFileException {
        if (entry.id().equals(ROOT.id())) {
            throw new IllegalArgumentException("The vault's own folder cannot be changed");
        }
        return node(entry);
    }

    private Node node(Entry entry) throws NoSuchFileException {
        final Node node = nodes.get(entry.id());
        if (node == null) {
            throw new NoSuchFileException(entry.name(), null, "It is not in the vault any more");
        }
        return node;
    }
}
