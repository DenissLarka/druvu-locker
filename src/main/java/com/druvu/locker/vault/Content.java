package com.druvu.locker.vault;

import java.util.UUID;

/**
 * Where the bytes of one version of a file are. Every version gets a new id, so chunks of two versions cannot be mixed.
 *
 * @param position the first byte of the first sealed chunk, counted from the start of the vault
 * @param size the length of the file itself, not of its sealed chunks
 */
public record Content(UUID id, long position, long size) {}
