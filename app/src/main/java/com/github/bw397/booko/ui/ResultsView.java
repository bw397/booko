package com.github.bw397.booko.ui;

import com.github.bw397.booko.model.Recommendation;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/** The suggestions screen: recommended books, each with a tick box. */
public final class ResultsView extends BorderPane {

    private final BookTable table;
    private final Label loadingText = new Label("Searching…");
    private final VBox loading = new VBox(12, new ProgressIndicator(), loadingText);

    public ResultsView(Runnable onBack, Consumer<String> openUrl, Consumer<List<Recommendation>> onContinue) {
        setPadding(new Insets(16));

        Label heading = new Label("Suggested books");
        heading.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Label hint = new Label("Tick the ones the reader might like. Double-click a row to open its page.");
        VBox top = new VBox(4, heading, hint);
        top.setPadding(new Insets(0, 0, 12, 0));
        setTop(top);

        table = new BookTable(openUrl, true, "No suitable books found. Try different favourites.");
        loading.setAlignment(Pos.CENTER);
        setCenter(loading);

        Button back = new Button("Back to profile");
        back.setOnAction(e -> onBack.run());
        setBottom(table.selectionBar(onContinue, back));
    }

    public void showProgress(String message) {
        loadingText.setText(message);
        setCenter(loading);
    }

    public void showResults(List<Recommendation> recommendations) {
        table.setBooks(recommendations);
        setCenter(table);
    }

    public void showError(String message) {
        setCenter(errorBox(message));
    }

    static VBox errorBox(String message) {
        Label label = new Label(message);
        label.setWrapText(true);
        label.setStyle("-fx-text-fill: #b00020;");
        VBox box = new VBox(label);
        box.setAlignment(Pos.CENTER);
        return box;
    }
}
