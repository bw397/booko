package com.github.bw397.booko.ui;

import com.github.bw397.booko.model.Gender;
import com.github.bw397.booko.model.ReaderProfile;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** First screen: who is reading, and what they already like. */
public final class ProfileView extends VBox {

    private final Spinner<Integer> age = new Spinner<>(1, 120, 10);
    private final ComboBox<Gender> gender = new ComboBox<>();
    private final List<TextField> favourites = new ArrayList<>();
    private final Button findButton = new Button("Find books");
    private final Label error = new Label();

    public ProfileView(ReaderProfile initial, Consumer<ReaderProfile> onSubmit, Runnable onSearchInstead) {
        setSpacing(16);
        setPadding(new Insets(24));
        setMaxWidth(560);

        Label heading = new Label("Reader profile");
        heading.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Label intro = new Label("Tell us about the reader, and three books or series they've enjoyed. "
                + "We'll look for similar books that suit them.");
        intro.setWrapText(true);

        age.setEditable(true);
        age.setPrefWidth(90);
        gender.getItems().setAll(Gender.values());
        gender.setValue(Gender.UNSPECIFIED);

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        ColumnConstraints labels = new ColumnConstraints();
        ColumnConstraints fields = new ColumnConstraints();
        fields.setHgrow(Priority.ALWAYS);
        form.getColumnConstraints().addAll(labels, fields);

        form.addRow(0, new Label("Age"), age);
        form.addRow(1, new Label("Gender"), gender);
        for (int i = 0; i < ReaderProfile.FAVOURITE_COUNT; i++) {
            TextField field = new TextField();
            field.setPromptText(switch (i) {
                case 0 -> "e.g. The Hobbit";
                case 1 -> "e.g. Percy Jackson";
                default -> "e.g. Wings of Fire";
            });
            field.setOnAction(e -> submit(onSubmit));
            favourites.add(field);
            form.addRow(2 + i, new Label("Favourite " + (i + 1)), field);
        }

        error.setStyle("-fx-text-fill: #b00020;");
        error.setWrapText(true);

        findButton.setDefaultButton(true);
        findButton.setOnAction(e -> submit(onSubmit));
        javafx.scene.control.Hyperlink searchInstead = new javafx.scene.control.Hyperlink(
                "Know what you want? Search for a title instead");
        searchInstead.setOnAction(e -> onSearchInstead.run());
        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(8, searchInstead, spacer, findButton);
        actions.setAlignment(Pos.CENTER_RIGHT);

        getChildren().addAll(heading, intro, form, error, actions);

        if (initial != null) {
            age.getValueFactory().setValue(initial.age());
            gender.setValue(initial.gender());
            for (int i = 0; i < Math.min(favourites.size(), initial.favourites().size()); i++) {
                favourites.get(i).setText(initial.favourites().get(i));
            }
        }
    }

    private void submit(Consumer<ReaderProfile> onSubmit) {
        // Commit a typed-but-not-yet-committed spinner value.
        try {
            age.getValueFactory().setValue(Integer.parseInt(age.getEditor().getText().strip()));
        } catch (NumberFormatException e) {
            error.setText("Age must be a number.");
            return;
        }
        List<String> titles = favourites.stream().map(TextField::getText).toList();
        if (titles.stream().anyMatch(t -> t == null || t.isBlank())) {
            error.setText("Please enter all three favourite books or series.");
            return;
        }
        try {
            ReaderProfile profile = new ReaderProfile(age.getValue(), gender.getValue(), titles);
            error.setText("");
            onSubmit.accept(profile);
        } catch (IllegalArgumentException e) {
            error.setText(e.getMessage());
        }
    }
}
