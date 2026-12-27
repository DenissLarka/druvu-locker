package com.druvu.locker.ui;

import atlantafx.base.theme.Styles;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

/**
 * The icons of folders and files, drawn from paths: three pictures are not worth an icon font.
 *
 * <p>The paths are copied from <a href="https://github.com/phosphor-icons/core">Phosphor Icons</a>, duotone (MIT, see
 * {@code NOTICE.md}): two layers of one colour, the one behind much weaker. The colour is the theme's.
 *
 * @author Deniss Larka <br>
 *     on 27 Dec 2026
 */
enum Icon {
    FOLDER(
            "M128,80H32V56a8,8,0,0,1,8-8H92.69a8,8,0,0,1,5.65,2.34Z",
            "M216,72H131.31L104,44.69A15.86,15.86,0,0,0,92.69,40H40A16,16,0,0,0,24,56V200.62A15.4,15.4,0,0,0,39.38,216H216.89A15.13,15.13,0,0,0,232,200.89V88A16,16,0,0,0,216,72ZM92.69,56l16,16H40V56ZM216,200H40V88H216Z"),
    OPEN_FOLDER(
            "M208,88v24H69.77a8,8,0,0,0-7.59,5.47L32,208V64a8,8,0,0,1,8-8H93.33a8,8,0,0,1,4.8,1.6L128,80h72A8,8,0,0,1,208,88Z",
            "M245,110.64A16,16,0,0,0,232,104H216V88a16,16,0,0,0-16-16H130.67L102.94,51.2a16.14,16.14,0,0,0-9.6-3.2H40A16,16,0,0,0,24,64V208a8,8,0,0,0,8,8H211.1a8,8,0,0,0,7.59-5.47l28.49-85.47A16.05,16.05,0,0,0,245,110.64ZM93.34,64,123.2,86.4A8,8,0,0,0,128,88h72v16H69.77a16,16,0,0,0-15.18,10.94L40,158.7V64Zm112,136H43.1l26.67-80H232Z"),
    FILE(
            "M208,88H152V32Z",
            "M213.66,82.34l-56-56A8,8,0,0,0,152,24H56A16,16,0,0,0,40,40V216a16,16,0,0,0,16,16H200a16,16,0,0,0,16-16V88A8,8,0,0,0,213.66,82.34ZM160,51.31,188.69,80H160ZM200,216H56V40h88V88a8,8,0,0,0,8,8h48V216Z");

    /** Beside a line of text. */
    static final double SMALL = 18;
    /** Beside a title. */
    static final double LARGE = 40;

    private static final double DRAWN_SIZE = 256;
    private static final double BEHIND_OPACITY = 0.2;

    private final String behind;
    private final String front;

    Icon(String behind, String front) {
        this.behind = behind;
        this.front = front;
    }

    /** Makes a new node each time, as a node can be in one place only. */
    Node node(double size) {
        final SVGPath weak = layer(behind);
        weak.setOpacity(BEHIND_OPACITY);
        // The empty square gives all icons the same size, whatever their paths fill of it.
        final Group drawn = new Group(new Rectangle(DRAWN_SIZE, DRAWN_SIZE, Color.TRANSPARENT), weak, layer(front));
        drawn.getTransforms().add(new Scale(size / DRAWN_SIZE, size / DRAWN_SIZE));
        // A layout asks for the size of a node before its transforms, and after those of what is inside it.
        return new Group(drawn);
    }

    private static SVGPath layer(String path) {
        final SVGPath layer = new SVGPath();
        layer.setContent(path);
        // The theme's classes for accented text. They set the fill, which a shape has just like a text.
        layer.getStyleClass().addAll(Styles.TEXT, Styles.ACCENT);
        return layer;
    }
}
