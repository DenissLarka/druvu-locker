package com.druvu.locker.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Suggests passwords made of random words, which are easier to write down and to type than random characters.
 *
 * <p>The list has 2,048 words, so each word is worth 11 bits and a password of six is worth 66: one of 7 x 10^19.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
final class PasswordWords {

    private static final int COUNT = 6;
    private static final List<String> WORDS = read();
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordWords() {}

    static String suggest() {
        return RANDOM.ints(COUNT, 0, WORDS.size()).mapToObj(WORDS::get).collect(Collectors.joining(" "));
    }

    private static List<String> read() {
        try (InputStream file = Objects.requireNonNull(PasswordWords.class.getResourceAsStream("words.txt"))) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .toList();
        } catch (IOException broken) {
            throw new UncheckedIOException("The word list cannot be read", broken);
        }
    }
}
