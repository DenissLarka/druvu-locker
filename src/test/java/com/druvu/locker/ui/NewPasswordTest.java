package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.Parent;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for choosing a password: the one rule, the second time, the suggestion. */
public class NewPasswordTest {

    private static final String GOOD = "sixteen letters!";

    private NewPassword password;
    private ScreenDriver screen;

    @BeforeMethod
    public void openTheFields() throws InterruptedException {
        final AtomicReference<NewPassword> built = new AtomicReference<>();
        screen = ScreenDriver.of(() -> {
            built.set(new NewPassword("Password", "Keep it."));
            return (Parent) built.get().node();
        });
        password = built.get();
    }

    @Test
    public void sixteenCharactersTypedTwiceAreEnough() throws InterruptedException {
        screen.type("Password", GOOD);
        assertThat(isComplete()).isFalse();

        screen.type("Password again", GOOD);

        assertThat(isComplete()).isTrue();
        assertThat(FxTestToolkit.call(password::password)).isEqualTo(GOOD.toCharArray());
    }

    @Test
    public void fifteenCharactersAreNotEnough() throws InterruptedException {
        screen.type("Password", GOOD.substring(1));
        screen.type("Password again", GOOD.substring(1));

        assertThat(isComplete()).isFalse();
    }

    @Test
    public void aDifferenceIsToldAtTheFirstWrongLetterAndNotBefore() throws InterruptedException {
        screen.type("Password", GOOD);

        screen.type("Password again", "sixt");
        assertThat(screen.labels()).doesNotContain("The two passwords differ");

        screen.type("Password again", "sixy");
        assertThat(screen.labels()).contains("The two passwords differ");
        assertThat(isComplete()).isFalse();
    }

    @Test
    public void aSuggestionCanBeReadAndIsTypedOnce() throws InterruptedException {
        screen.type("Password", GOOD);
        screen.type("Password again", GOOD);
        assertThat(screen.shows(GOOD)).isFalse();

        screen.press("Suggest a password");

        final String suggested = screen.typed("Password");
        assertThat(suggested).isNotEqualTo(GOOD);
        assertThat(screen.shows(suggested)).isTrue();
        assertThat(isComplete()).isFalse();

        screen.type("Password again", suggested);
        assertThat(isComplete()).isTrue();
    }

    private boolean isComplete() throws InterruptedException {
        return FxTestToolkit.call(() -> password.completeProperty().get());
    }
}
