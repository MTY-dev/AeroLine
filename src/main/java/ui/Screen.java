package ui;

import javafx.scene.Node;

/** One page of the main window. refresh() reloads its data when the page is shown again. */
public interface Screen {

    Node getView();

    default void refresh() {
    }
}
