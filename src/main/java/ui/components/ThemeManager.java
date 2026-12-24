package ui.components;

import javafx.scene.Scene;
import javafx.scene.control.DialogPane;

/** Light and dark theme: the dark stylesheet is added on top of the base one. */
public final class ThemeManager {

    private static final String BASE = "/ui/aeroline.css";
    private static final String DARK = "/ui/aeroline-dark.css";
    private static boolean dark;

    private ThemeManager() {
    }

    public static boolean isDark() {
        return dark;
    }

    public static void toggle(Scene scene) {
        dark = !dark;
        apply(scene);
    }

    public static void apply(Scene scene) {
        scene.getStylesheets().setAll(url(BASE));
        if (dark) {
            scene.getStylesheets().add(url(DARK));
        }
    }

    public static void apply(DialogPane pane) {
        pane.getStylesheets().setAll(url(BASE));
        if (dark) {
            pane.getStylesheets().add(url(DARK));
        }
    }

    private static String url(String path) {
        return ThemeManager.class.getResource(path).toExternalForm();
    }
}
