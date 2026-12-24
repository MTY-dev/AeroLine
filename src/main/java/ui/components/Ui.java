package ui.components;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ui.AeroLineApp;
import util.AppException;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/** Small helpers shared by every screen: messages, layout pieces, tables and safe controller calls. */
public final class Ui {

    /** Test seam: when set, messages are recorded instead of shown and modal dialogs are not opened. */
    private static List<String> recorded;
    private static String recordedPin;

    private Ui() {
    }

    /** Used by the automated UI test only. pin is what askPin returns. null switches the normal dialogs back on. */
    public static void recordMessages(List<String> sink, String pin) {
        recorded = sink;
        recordedPin = pin;
    }

    /** Shows a modal dialog and waits (every screen opens its dialogs through here). */
    public static <R> Optional<R> showAndWait(Dialog<R> d) {
        if (recorded != null) {
            recorded.add("DIALOG " + d.getHeaderText());
            return Optional.empty();
        }
        return d.showAndWait();
    }

    // ---------- calling controllers ----------

    /**
     * Runs a controller call and shows its business, validation or database error in a dialog.
     * Returns null when the call failed, so the screen keeps its current state.
     */
    public static <T> T call(Supplier<T> action) {
        try {
            return action.get();
        } catch (AppException | IllegalArgumentException | IllegalStateException e) {
            error("Please check", e.getMessage());
        } catch (SecurityException e) {
            error("Not allowed", e.getMessage());
        } catch (RuntimeException e) {
            e.printStackTrace();
            error("Something went wrong", "An unexpected error occurred: " + e.getMessage());
        }
        return null;
    }

    /** Same as call for actions without a result; true when it worked. */
    public static boolean run(Runnable action) {
        return call(() -> {
            action.run();
            return Boolean.TRUE;
        }) != null;
    }

    // ---------- messages ----------

    public static void error(String title, String message) {
        show(Alert.AlertType.ERROR, title, message);
    }

    public static void info(String title, String message) {
        show(Alert.AlertType.INFORMATION, title, message);
    }

    public static boolean confirm(String title, String message) {
        if (recorded != null) {
            recorded.add("CONFIRM " + title + ": " + message);
            return true;
        }
        Alert alert = alert(Alert.AlertType.CONFIRMATION, title, message);
        return alert.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    private static void show(Alert.AlertType type, String title, String message) {
        if (recorded != null) {
            recorded.add(type + " " + title + ": " + message);
            return;
        }
        alert(type, title, message).showAndWait();
    }

    private static Alert alert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type, message == null ? "" : message, type == Alert.AlertType.CONFIRMATION
                ? new ButtonType[]{ButtonType.OK, ButtonType.CANCEL} : new ButtonType[]{ButtonType.OK});
        alert.setTitle("AeroLine");
        alert.setHeaderText(title);
        if (AeroLineApp.stage() != null && AeroLineApp.stage().getScene() != null) {
            alert.initOwner(AeroLineApp.stage());
        }
        ThemeManager.apply(alert.getDialogPane());
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        alert.getDialogPane().setMinWidth(420);
        return alert;
    }

    /** Asks for the 4-digit wallet PIN; empty when the user cancels. */
    public static Optional<String> askPin(String message) {
        if (recorded != null) {
            return Optional.ofNullable(recordedPin);
        }
        Dialog<String> d = dialog("Wallet PIN");
        PasswordField pin = new PasswordField();
        pin.setPromptText("4-digit PIN");
        d.getDialogPane().setContent(new VBox(10, new Label(message), pin));
        d.setResultConverter(b -> b == ButtonType.OK ? pin.getText() : null);
        return d.showAndWait();
    }

    public static <R> Dialog<R> dialog(String title) {
        Dialog<R> d = new Dialog<>();
        d.setTitle("AeroLine");
        d.setHeaderText(title);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        ThemeManager.apply(d.getDialogPane());
        if (AeroLineApp.stage() != null && AeroLineApp.stage().getScene() != null) {
            d.initOwner(AeroLineApp.stage());
        }
        return d;
    }

    // ---------- layout ----------

    public static Label h1(String text) {
        return styled(new Label(text), "h1");
    }

    public static Label h2(String text) {
        return styled(new Label(text), "h2");
    }

    public static Label muted(String text) {
        Label l = styled(new Label(text), "muted");
        l.setWrapText(true);
        return l;
    }

    public static <T extends Node> T styled(T node, String... classes) {
        node.getStyleClass().addAll(classes);
        return node;
    }

    public static Button button(String text, String style, Runnable action) {
        Button b = styled(new Button(text), style);
        b.setOnAction(e -> action.run());
        return b;
    }

    public static VBox card(Node... children) {
        VBox box = styled(new VBox(12, children), "card");
        box.setPadding(new Insets(18));
        return box;
    }

    /** Page layout: title, subtitle, then the content, inside a scroll pane. */
    public static ScrollPane page(String title, String subtitle, Node... content) {
        VBox box = new VBox(16);
        box.setPadding(new Insets(24));
        box.getChildren().add(h1(title));
        if (subtitle != null) {
            box.getChildren().add(muted(subtitle));
        }
        box.getChildren().addAll(content);
        ScrollPane scroll = styled(new ScrollPane(box), "page-scroll");
        scroll.setFitToWidth(true);
        return scroll;
    }

    /** Labels and buttons keep their full text; combo boxes and date pickers get a compact width. */
    public static HBox row(Node... children) {
        for (Node n : children) {
            if (n instanceof javafx.scene.control.Labeled l && !(n instanceof javafx.scene.control.CheckBox)) {
                l.setMinWidth(Region.USE_PREF_SIZE);
            } else if (n instanceof javafx.scene.control.ComboBox<?> c && c.getPrefWidth() < 0) {
                c.setPrefWidth(170);
                c.setMinWidth(140);
            } else if (n instanceof javafx.scene.control.DatePicker d && d.getPrefWidth() < 0) {
                d.setPrefWidth(150);
            }
        }
        HBox box = new HBox(10, children);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    public static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /** Two-column label/field grid for forms. */
    public static GridPane form(Object... labelAndField) {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        for (int i = 0; i < labelAndField.length; i += 2) {
            grid.add(new Label((String) labelAndField[i]), 0, i / 2);
            grid.add((Node) labelAndField[i + 1], 1, i / 2);
        }
        return grid;
    }

    /** Label: value pairs in two columns. */
    public static GridPane details(String... labelAndValue) {
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(6);
        for (int i = 0; i < labelAndValue.length; i += 2) {
            grid.add(muted(labelAndValue[i]), 0, i / 2);
            Label value = new Label(labelAndValue[i + 1]);
            value.setStyle("-fx-font-weight: bold;");
            grid.add(value, 1, i / 2);
        }
        return grid;
    }

    // ---------- tables ----------

    public static <S> TableView<S> table() {
        TableView<S> t = new TableView<>();
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        t.setPrefHeight(360);
        return t;
    }

    public static <S> TableColumn<S, String> column(String title, Function<S, Object> value) {
        TableColumn<S, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> {
            Object v = value.apply(cd.getValue());
            return new SimpleStringProperty(v == null ? "" : v.toString());
        });
        return c;
    }

    public static <S, V> TableColumn<S, V> objectColumn(String title, Function<S, V> value) {
        TableColumn<S, V> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> new SimpleObjectProperty<>(value.apply(cd.getValue())));
        return c;
    }

    public static ButtonBar buttons(Button... buttons) {
        ButtonBar bar = new ButtonBar();
        bar.getButtons().addAll(buttons);
        return bar;
    }

    // ---------- images ----------

    /** Converts the AWT image of the QR code generator without the javafx.swing module. */
    public static Image toFx(BufferedImage img) {
        WritableImage out = new WritableImage(img.getWidth(), img.getHeight());
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                out.getPixelWriter().setArgb(x, y, img.getRGB(x, y));
            }
        }
        return out;
    }
}
