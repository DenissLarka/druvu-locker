/**
 * Druvu Locker - a demo desktop app that keeps files and folders in one encrypted vault, on the druvu-lib-fx toolkit.
 *
 * <p>The JavaFX modules come from the JDK (a build with JavaFX inside, such as Azul Zulu FX).
 */
module com.druvu.locker {
    requires com.druvu.lib.fx;
    requires java.logging;

    // JavaFX creates the Application subclass by reflection.
    exports com.druvu.locker to
            javafx.graphics;
}
