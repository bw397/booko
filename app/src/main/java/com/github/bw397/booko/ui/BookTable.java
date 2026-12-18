package com.github.bw397.booko.ui;

import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.Recommendation;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/** A table of books with a tick box per row, shared by the suggestions and search screens. */
public final class BookTable extends TableView<BookTable.Row> {

    /** One row: a book plus whether the user ticked it. */
    public static final class Row {
        private final Recommendation recommendation;
        private final BooleanProperty selected = new SimpleBooleanProperty(false);

        Row(Recommendation recommendation) {
            this.recommendation = recommendation;
        }

        public Recommendation recommendation() {
            return recommendation;
        }

        public BooleanProperty selectedProperty() {
            return selected;
        }
    }

    private final ObservableList<Row> rows = FXCollections.observableArrayList(
            row -> new javafx.beans.Observable[]{row.selectedProperty()});

    /**
     * @param openUrl     opens a book's page (double-click)
     * @param showReasons whether to show the "Why" column (suggestions only)
     * @param placeholder text shown when there are no rows
     */
    public BookTable(Consumer<String> openUrl, boolean showReasons, String placeholder) {
        setItems(rows);
        setEditable(true);
        setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        setPlaceholder(new Label(placeholder));

        TableColumn<Row, Boolean> pick = new TableColumn<>("✓");
        pick.setCellValueFactory(c -> c.getValue().selectedProperty());
        pick.setCellFactory(CheckBoxTableCell.forTableColumn(pick));
        pick.setEditable(true);
        pick.setSortable(false);
        pick.setPrefWidth(40);
        pick.setMaxWidth(40);

        TableColumn<Row, Integer> year = new TableColumn<>("Year");
        year.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().recommendation().book().year()));
        year.setPrefWidth(60);

        List<TableColumn<Row, ?>> columns = new ArrayList<>(List.of(pick,
                text("Title", r -> r.book().title(), 220),
                text("Author", r -> r.book().authorLine(), 150),
                year,
                text("Audience", r -> r.audiences().stream()
                        .map(Audience::toString).collect(Collectors.joining(", ")), 120),
                text("Rating", r -> r.book().rating() == null ? ""
                        : String.format(Locale.ROOT, "%.1f (%d)", r.book().rating(), r.book().ratingsCount()), 80),
                text("Free copy", r -> r.book().freeEbook() ? "Likely" : "", 75)));
        if (showReasons) columns.add(text("Why", Recommendation::reason, 260));
        columns.add(text("Source", r -> r.book().source(), 100));
        getColumns().addAll(columns);

        setRowFactory(tv -> {
            TableRow<Row> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    String url = row.getItem().recommendation().book().url();
                    if (url != null) openUrl.accept(url);
                }
            });
            return row;
        });
    }

    private static TableColumn<Row, String> text(String name, Function<Recommendation, String> value, double width) {
        TableColumn<Row, String> col = new TableColumn<>(name);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(value.apply(c.getValue().recommendation())));
        col.setPrefWidth(width);
        return col;
    }

    public ObservableList<Row> rows() {
        return rows;
    }

    public void setBooks(List<Recommendation> books) {
        rows.setAll(books.stream().map(Row::new).toList());
    }

    /**
     * Replaces the unticked rows with {@code books}, keeping ticked rows (at the top) so picks survive a new search.
     */
    public void replaceUnticked(List<Recommendation> books) {
        List<Row> keep = rows.stream().filter(r -> r.selectedProperty().get()).toList();
        List<Row> next = new ArrayList<>(keep);
        for (Recommendation r : books) {
            boolean present = keep.stream().anyMatch(k -> sameBook(k.recommendation(), r));
            if (!present) next.add(new Row(r));
        }
        rows.setAll(next);
    }

    private static boolean sameBook(Recommendation a, Recommendation b) {
        return a.book().source().equals(b.book().source()) && a.book().id().equals(b.book().id());
    }

    public List<Recommendation> selected() {
        return rows.stream().filter(r -> r.selectedProperty().get()).map(Row::recommendation).toList();
    }

    /** The bottom bar: {@code leading} buttons, then select all / none, a count and Continue. */
    public HBox selectionBar(Consumer<List<Recommendation>> onContinue, Node... leading) {
        Button all = new Button("Select all");
        all.setOnAction(e -> rows.forEach(r -> r.selectedProperty().set(true)));
        Button none = new Button("Select none");
        none.setOnAction(e -> rows.forEach(r -> r.selectedProperty().set(false)));
        Button next = new Button("Continue");
        next.disableProperty().bind(Bindings.createBooleanBinding(() -> selected().isEmpty(), rows));
        next.setOnAction(e -> onContinue.accept(selected()));
        Label status = new Label();
        status.textProperty().bind(Bindings.createStringBinding(
                () -> rows.isEmpty() ? "" : selected().size() + " of " + rows.size() + " selected", rows));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, leading);
        bar.getChildren().addAll(all, none, spacer, status, next);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(12, 0, 0, 0));
        return bar;
    }
}
