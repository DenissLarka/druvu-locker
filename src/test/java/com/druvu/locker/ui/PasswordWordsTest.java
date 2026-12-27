package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.testng.annotations.Test;

/** Unit test for the suggested passwords: six words, from the whole list, long enough for the one rule. */
public class PasswordWordsTest {

    @Test
    public void aSuggestionIsSixWords() {
        assertThat(PasswordWords.suggest()).matches("[a-z]+( [a-z]+){5}");
    }

    @Test
    public void everySuggestionIsLongEnough() {
        assertThat(IntStream.range(0, 1_000).mapToObj(n -> PasswordWords.suggest()))
                .allMatch(suggested -> suggested.length() >= NewPassword.MIN_LENGTH)
                .doesNotHaveDuplicates();
    }

    @Test
    public void allWordsOfTheListAreUsed() {
        final Set<String> seen = IntStream.range(0, 10_000)
                .mapToObj(n -> PasswordWords.suggest())
                .flatMap(suggested -> Stream.of(suggested.split(" ")))
                .collect(Collectors.toSet());

        // 60,000 draws: that one of 2,048 words is missed has a chance of 1 in 2.6 billion.
        assertThat(seen).hasSize(2_048);
    }
}
