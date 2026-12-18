package com.github.bw397.booko.ui;

import com.github.bw397.booko.model.Recommendation;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/** Search for specific books by title or author, instead of getting suggestions. */
public final class SearchView extends BorderPane {

    private final BookTable table;
    private final TextField query = new TextField();
    private final Button searchButton = new Button("Search");
    private final Label loadingText = new Label("Searching…");
    private final VBox loading = new VBox(12, new ProgressIndicator(), loadingText);

    /**
     * @param onSearch   runs a search for the typed text; the caller reports back with {@link #showResults} etc.
     * @param onContinue receives the ticked books
     */
    public SearchView(Runnable onBack, Consumer<String> openUrl, Consumer<String> onSearch,
                      Consumer<List<Recommendation>> onContinue) {
        setPadding(new Insets(16));

        Label heading = new Label("Search for a book");
        heading.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Label hint = new Label("Search by title or author. Ticked books stay ticked when you search again, "
                + "so you can collect several.");
        query.setPromptText("e.g. Treasure Island, or Edith Nesbit");
        HBox.setHgrow(query, Priority.ALWAYS);
        Runnable search = () -> {
            String text = query.getText().strip();
            if (!text.isEmpty()) onSearch.accept(text);
        };
        query.setOnAction(e -> search.run());
        searchButton.setOnAction(e -> search.run());
        HBox bar = new HBox(8, query, searchButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox top = new VBox(6, heading, hint, bar);
        top.setPadding(new Insets(0, 0, 12, 0));
        setTop(top);

        table = new BookTable(openUrl, false, "No books found. Try fewer words, or the author's surname.");
        loading.setAlignment(Pos.CENTER);
        setCenter(table);
        table.setPlaceholder(new Label("Type a title or author above and press Enter."));

        Button back = new Button("Back");
        back.setOnAction(e -> onBack.run());
        setBottom(table.selectionBar(onContinue, back));
    }

    public void focusQuery() {
        query.requestFocus();
    }

    public void showProgress(String message) {
        loadingText.setText(message);
        searchButton.setDisable(true);
        setCenter(loading);
    }

    public void showResults(List<Recommendation> books) {
        searchButton.setDisable(false);
        table.setPlaceholder(new Label("No books found. Try fewer words, or the author's surname."));
        table.replaceUnticked(books);
        setCenter(table);
    }

    public void showError(String message) {
        searchButton.setDisable(false);
        VBox box = ResultsView.errorBox(message);
        Button dismiss = new Button("Back to results");
        dismiss.setOnAction(e -> setCenter(table));
        box.getChildren().add(dismiss);
        box.setSpacing(10);
        setCenter(box);
    }
}
