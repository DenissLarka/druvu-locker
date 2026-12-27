package com.druvu.locker.vault;

/**
 * A name that a copy finds taken where it goes.
 *
 * @param path the name, with the folders before it when it is in a folder of what is copied: "Photos/one.jpg"
 * @param numbered what the new file is called when both are kept: "one (2).jpg"
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record TakenName(String path, String numbered) {}
