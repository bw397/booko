package com.github.bw397.booko.ui;

import com.github.bw397.booko.download.DownloadCandidate;
import com.github.bw397.booko.download.DownloadFinder;
import com.github.bw397.booko.download.DownloadManager;
import com.github.bw397.booko.model.BookInfo;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** Shows the files the download sources have for the ticked books, and what couldn't be found. */
public final class FindDownloadsView extends BorderPane {

    private static final class Row {
        final DownloadCandidate candidate;
        final BooleanProperty selected = new SimpleBooleanProperty();

        Row(DownloadCandidate candidate, boolean selected) {
            this.candidate = candidate;
            this.selected.set(selected);
        }
    }

    private final ObservableList<Row> rows = FXCollections.observableArrayList(
            r -> new javafx.beans.Observable[]{r.selected});
    private final TableView<Row> table = new TableView<>(rows);
    private final ObservableList<BookInfo> missing = FXCollections.observableArrayList();
    private final Label loadingText = new Label("Searching…");
    private final VBox loading = new VBox(12, new ProgressIndicator(), loadingText);
    private final Label notes = new Label();
    private final VBox body = new VBox(8);

    public FindDownloadsView(Runnable onBack, Consumer<String> openUrl, Runnable onPreferences,
                             Consumer<List<DownloadCandidate>> onDownload) {
        setPadding(new Insets(16));

        Label heading = new Label("Downloads found");
        heading.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Label hint = new Label("The best file for each book is ticked. Change the ticks to pick other formats.");
        VBox top = new VBox(4, heading, hint);
        top.setPadding(new Insets(0, 0, 12, 0));
        setTop(top);

        buildTable(openUrl);

        ListView<BookInfo> missingList = new ListView<>(missing);
        missingList.setPrefHeight(130);
        missingList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(BookInfo book, boolean empty) {
                super.updateItem(book, empty);
                setText(empty || book == null ? null : book.title() + " — " + book.authorLine());
            }
        });
        missingList.setOnMouseClicked(e -> {
            BookInfo book = missingList.getSelectionModel().getSelectedItem();
            if (e.getClickCount() == 2 && book != null) openUrl.accept(libraryUrl(book));
        });
        Button library = new Button("Find in a library");
        library.disableProperty().bind(missingList.getSelectionModel().selectedItemProperty().isNull());
        library.setOnAction(e -> openUrl.accept(libraryUrl(missingList.getSelectionModel().getSelectedItem())));
        Label missingHeading = new Label("No copy of these books found:");
        missingHeading.setStyle("-fx-font-weight: bold;");
        VBox missingBox = new VBox(6, missingHeading, missingList, library);
        missingBox.visibleProperty().bind(Bindings.isNotEmpty(missing));
        missingBox.managedProperty().bind(missingBox.visibleProperty());

        notes.setWrapText(true);
        notes.setStyle("-fx-text-fill: #b00020;");
        notes.managedProperty().bind(notes.textProperty().isNotEmpty());

        VBox.setVgrow(table, Priority.ALWAYS);
        body.getChildren().addAll(table, notes, missingBox);

        loading.setAlignment(Pos.CENTER);
        setCenter(loading);

        Button back = new Button("Back to suggestions");
        back.setOnAction(e -> onBack.run());
        Button prefs = new Button("Preferences…");
        prefs.setOnAction(e -> onPreferences.run());
        Button download = new Button();
        download.setDefaultButton(true);
        download.textProperty().bind(Bindings.createStringBinding(
                () -> "Download " + selected().size() + " file(s)", rows));
        download.disableProperty().bind(Bindings.createBooleanBinding(() -> selected().isEmpty(), rows));
        download.setOnAction(e -> onDownload.accept(selected()));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bottom = new HBox(8, back, prefs, spacer, download);
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.setPadding(new Insets(12, 0, 0, 0));
        setBottom(bottom);
    }

    private void buildTable(Consumer<String> openUrl) {
        table.setEditable(true);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("None of the ticked books are available from the enabled sources."));

        TableColumn<Row, Boolean> pick = new TableColumn<>("✓");
        pick.setCellValueFactory(c -> c.getValue().selected);
        pick.setCellFactory(CheckBoxTableCell.forTableColumn(pick));
        pick.setEditable(true);
        pick.setSortable(false);
        pick.setPrefWidth(40);
        pick.setMaxWidth(40);

        table.getColumns().addAll(List.of(pick,
                text("Book", c -> c.requested().title(), 200),
                text("Found", c -> c.title() + " — " + c.author(), 240),
                text("Format", c -> c.variant(), 220),
                text("Size", c -> DownloadManager.humanSize(c.sizeBytes()), 70),
                text("Source", DownloadCandidate::source, 130)));

        table.setRowFactory(tv -> {
            var row = new javafx.scene.control.TableRow<Row>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty() && row.getItem().candidate.pageUrl() != null) {
                    openUrl.accept(row.getItem().candidate.pageUrl());
                }
            });
            return row;
        });
    }

    private static TableColumn<Row, String> text(String name, Function<DownloadCandidate, String> value, double w) {
        TableColumn<Row, String> col = new TableColumn<>(name);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(value.apply(c.getValue().candidate)));
        col.setPrefWidth(w);
        return col;
    }

    static String libraryUrl(BookInfo book) {
        return "https://search.worldcat.org/search?q="
                + com.github.bw397.booko.source.Http.encode(book.title() + " " + book.authorLine());
    }

    public void showProgress(String message) {
        loadingText.setText(message);
        setCenter(loading);
    }

    public void showResult(DownloadFinder.Result result) {
        rows.clear();
        for (Map.Entry<BookInfo, List<DownloadCandidate>> e : result.candidates().entrySet()) {
            boolean first = true;
            for (DownloadCandidate c : e.getValue()) {
                rows.add(new Row(c, first));
                first = false;
            }
        }
        missing.setAll(result.notFound());
        notes.setText(result.errors().isEmpty() ? ""
                : "Some searches failed, so a few books may be missing above:\n" + String.join("\n", result.errors()));
        setCenter(body);
    }

    public void showError(String message) {
        Label label = new Label(message);
        label.setWrapText(true);
        label.setStyle("-fx-text-fill: #b00020;");
        VBox box = new VBox(label);
        box.setAlignment(Pos.CENTER);
        setCenter(box);
    }

    private List<DownloadCandidate> selected() {
        return rows.stream().filter(r -> r.selected.get()).map(r -> r.candidate).toList();
    }
}
