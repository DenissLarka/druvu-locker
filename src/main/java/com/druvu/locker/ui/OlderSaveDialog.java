package com.druvu.locker.ui;

import javafx.stage.Window;

/**
 * Tells the user that the last change is missing, because the vault file was damaged after it.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
final class OlderSaveDialog {

    private OlderSaveDialog() {}

    static void show(Window owner) {
        new Question<Void>(MainView.APP_NAME, "The last change is missing", "OK")
                .explained("The vault file is damaged, so it was opened as it was before the last change."
                        + " Look at what you changed last, and do it again if it is not there.")
                .tell(owner);
    }
}
