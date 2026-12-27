package com.druvu.locker.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.prefs.Prefs;
import com.druvu.lib.fx.theme.ThemeManager;
import com.druvu.locker.TestFolder;
import com.druvu.locker.vault.Vault;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/** Unit test for the window: which screen it shows from the start to the lock, and what may close it. */
public class MainViewTest {

    private static final String PASSWORD = "a password to test with";
    private static final String CREATE = "Create vault";
    private static final String UNLOCK = "Unlock";
    /** Only the open vault has this button. */
    private static final String LOCK = "Lock";

    private TestFolder folder;
    private Path location;
    private TestClock clock;
    private Stage stage;
    private MainView mainView;
    private ScreenDriver screen;

    @BeforeMethod
    public void makeAFolder() throws IOException {
        folder = TestFolder.create();
        location = folder.path().resolve("vault.locker");
        clock = new TestClock();
    }

    @AfterMethod(alwaysRun = true)
    public void closeAll() throws IOException, InterruptedException {
        FxTestToolkit.run(() -> mainView.close());
        ScreenDriver.closeAllWindows();
        folder.close();
    }

    @Test
    public void theAppsTitleBarReplacesTheSystemOne() throws InterruptedException {
        start();

        assertThat(FxTestToolkit.call(mainView::getTop)).isInstanceOf(HeaderBar.class);
        assertThat(stage.getStyle()).isEqualTo(StageStyle.EXTENDED);
    }

    @Test
    public void aNewVaultIsOpenAndTheNextStartAsksForItsPassword() throws InterruptedException {
        start();
        assertThat(screen.isAt("Where it goes")).isTrue();
        screen.type("Where it goes", location.toString());
        screen.type("Password", PASSWORD);
        screen.type("Password again", PASSWORD);

        screen.press(CREATE);
        screen.awaitButton(LOCK);

        restart();
        assertThat(screen.hasButton(UNLOCK)).isTrue();
        assertThat(screen.labels()).contains(HomePath.shown(location));
        assertThat(screen.isAt("Password")).isTrue();
    }

    @Test
    public void aMissingVaultCanBeReplacedByANewOne() throws IOException, InterruptedException {
        startUnlocked();
        FxTestToolkit.run(() -> mainView.close());
        Files.delete(location);

        restart();
        screen.awaitLabel("There is no file " + HomePath.shown(location));

        screen.press("New vault...");
        assertThat(screen.hasButton(CREATE)).isTrue();
    }

    @Test
    public void aLockAsksForThePasswordAtOnceAndAgain() throws IOException, InterruptedException {
        startUnlocked();

        for (int i = 0; i < 3; i++) {
            screen.press(LOCK);
            assertThat(screen.hasButton(UNLOCK)).isTrue();
            assertThat(screen.typed("Password")).isEmpty();
            assertThat(screen.isAt("Password")).isTrue();

            unlock();
        }
    }

    @Test
    public void aLockThatTheUserWantsIsAskedFirst() throws IOException, InterruptedException {
        startUnlocked();
        final TestScreen atWork = new TestScreen();
        show(atWork);

        assertThat(isLockedByTheUser()).isFalse();
        atWork.mayLeave.set(true);
        assertThat(isLockedByTheUser()).isTrue();
    }

    @Test
    public void theLockAfterATimeAsksNobody() throws IOException, InterruptedException {
        startUnlocked();
        show(new TestScreen()); // would not let the user go

        comeBackAfter(Duration.ofMinutes(10));

        unlock();
    }

    @Test
    public void theLockAfterATimeClosesTheDialogsAndMenus() throws IOException, InterruptedException {
        startUnlocked();
        FxTestToolkit.run(() -> OlderSaveDialog.show(stage));
        screen.openMenu("Vault");
        assertThat(FxTestToolkit.call(() -> List.copyOf(Window.getWindows()))).hasSize(3);

        comeBackAfter(Duration.ofMinutes(10));

        assertThat(screen.hasButton(UNLOCK)).isTrue();
        assertThat(FxTestToolkit.call(() -> List.copyOf(Window.getWindows()))).containsExactly(stage);
    }

    @Test
    public void theTimeUntilTheLockIsAPreference() throws IOException, InterruptedException {
        prefs().putInt("lock.after.minutes", 1);
        startUnlocked();
        FxTestToolkit.run(() -> clock.goOn(Duration.ofMinutes(1)));

        screen.awaitButton(UNLOCK);
    }

    @Test
    public void aScreenWithSomethingRunningKeepsTheWindow() throws InterruptedException {
        start();
        final TestScreen atWork = new TestScreen();
        show(atWork);

        screen.askToClose();
        assertThat(FxTestToolkit.call(stage::isShowing)).isTrue();

        atWork.mayLeave.set(true);
        screen.askToClose();
        assertThat(FxTestToolkit.becomesTrue(() -> !stage.isShowing())).isTrue();
    }

    @Test
    public void theWindowGoesOnceTheVaultIsClosed() throws IOException, InterruptedException {
        startUnlocked();

        screen.askToClose();

        assertThat(FxTestToolkit.becomesTrue(() -> !stage.isShowing())).isTrue();
        Vault.open(location, PASSWORD.toCharArray()).close(); // refused while another one holds the file
    }

    @Test
    public void everyScreenBringsItsControlsForTheTitleBar() throws InterruptedException {
        start();
        final TestScreen next = new TestScreen();

        show(next);

        assertThat(screen.hasButton("Left")).isTrue();
        assertThat(screen.hasButton("Right")).isTrue();
        assertThat(next.wasInTheWindow).isTrue();
    }

    @Test
    public void aDamagedLastSaveIsTold() throws IOException, InterruptedException {
        try (Vault vault = Vault.create(location, PASSWORD.toCharArray())) {
            vault.addFolder(vault.root(), "papers");
        }
        flipTheLastBit(); // the newest index is the last thing in the file
        startLocked();

        unlock();

        final ScreenDriver dialog = screen.awaitDialog();
        assertThat(dialog.labels()).contains("The last change is missing");
        dialog.press("OK");
        assertThat(screen.hasDialog()).isFalse();
    }

    private void flipTheLastBit() throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(location.toFile(), "rw")) {
            file.seek(file.length() - 1);
            final int last = file.read();
            file.seek(file.length() - 1);
            file.write(last ^ 1);
        }
    }

    private void startUnlocked() throws IOException, InterruptedException {
        Vault.create(location, PASSWORD.toCharArray()).close();
        startLocked();
        unlock();
    }

    private void startLocked() throws InterruptedException {
        new LastVault(prefs()).remember(location);
        start();
    }

    private void restart() throws InterruptedException {
        FxTestToolkit.run(() -> mainView.close());
        ScreenDriver.closeAllWindows();
        start();
    }

    private void start() throws InterruptedException {
        stage = FxTestToolkit.call(Stage::new);
        screen = ScreenDriver.inWindow(stage, () -> {
            mainView = new MainView(stage, new ThemeManager(), prefs(), clock);
            return mainView;
        });
    }

    private Prefs prefs() {
        return new Prefs(folder.path().resolve("app.properties"));
    }

    private void unlock() throws InterruptedException {
        screen.type("Password", PASSWORD);
        screen.press(UNLOCK);
        screen.awaitButton(LOCK);
    }

    private void show(Screen next) throws InterruptedException {
        FxTestToolkit.run(() -> mainView.show(next));
    }

    /** Nobody uses the app for this time, and then somebody presses a key. */
    private void comeBackAfter(Duration time) throws InterruptedException {
        FxTestToolkit.run(() -> {
            clock.goOn(time);
            Event.fireEvent(
                    mainView, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SHIFT, true, false, false, false));
        });
    }

    private boolean isLockedByTheUser() throws InterruptedException {
        FxTestToolkit.run(() -> mainView.lock());
        return screen.hasButton(UNLOCK);
    }

    /** A screen with something running, which the user does not want to end until the test says so. */
    private static final class TestScreen implements Screen {

        private final AtomicBoolean mayLeave = new AtomicBoolean();
        private final AtomicBoolean wasInTheWindow = new AtomicBoolean();
        private final Node node = new Pane();

        @Override
        public Node node() {
            return node;
        }

        @Override
        public List<Node> titleBarLeft() {
            return List.of(new Button("Left"));
        }

        @Override
        public List<Node> titleBarRight() {
            return List.of(new Button("Right"));
        }

        @Override
        public void shown() {
            wasInTheWindow.set(node.getScene() != null);
        }

        @Override
        public boolean askToLeave() {
            return mayLeave.get();
        }
    }
}
