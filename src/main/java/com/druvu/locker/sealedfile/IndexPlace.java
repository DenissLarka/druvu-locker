package com.druvu.locker.sealedfile;

/**
 * Where the current index is in the vault file.
 *
 * @param position the index's first byte, counted from the start of the file
 * @param size its sealed length in bytes
 */
record IndexPlace(long position, long size) {}
