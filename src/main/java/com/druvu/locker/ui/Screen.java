package com.druvu.locker.ui;

import java.util.List;
import javafx.scene.Node;

/**
 * What the window shows at a time: the part under the title bar, and its controls in the title bar.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
interface Screen {

    Node node();

    /** The controls beside the name of the app. */
    default List<Node> titleBarLeft() {
        return List.of();
    }

    /** The controls at the other end of the title bar. */
    default List<Node> titleBarRight() {
        return List.of();
    }

    /** It is in the window now: the time to put the cursor where the user starts. */
    default void shown() {}

    /** Whether something runs that the user waits for, so that this is no time to lock the vault unasked. */
    default boolean isBusy() {
        return false;
    }

    /**
     * The user wants to go on to another screen, or to close the window. A screen with something running asks whether
     * to end it, and ends it after a yes.
     *
     * @return whether the window may go on
     */
    default boolean askToLeave() {
        return true;
    }
}
