package com.druvu.locker.vault;

/**
 * What was typed to find entries by name. It is in a name in the same way as two names are the same: upper and lower
 * case do not count, nor do the two forms that Unicode has for an accented letter.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
public record SearchText(String text) {

    public SearchText {
        text = Names.key(text.strip());
    }

    public boolean isEmpty() {
        return text.isEmpty();
    }

    public boolean isIn(String name) {
        return Names.key(name).contains(text);
    }
}
