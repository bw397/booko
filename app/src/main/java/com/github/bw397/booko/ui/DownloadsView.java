package com.github.bw397.booko.ui;

import com.github.bw397.booko.download.DownloadItem;
import com.github.bw397.booko.download.DownloadManager;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.ProgressBarTableCell;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The download manager: queue, progress, cancel / retry. */
public final class DownloadsView extends BorderPane {

    public DownloadsView(DownloadManager manager, Runnable onBack, Supplier<Path> folder, Consumer<String> open) {
        setPadding(new Insets(16));

        Label heading = new Label("Downloads");
        heading.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Label hint = new Label("Double-click a finished download to open it.");
        VBox top = new VBox(4, heading, hint);
        top.setPadding(new Insets(0, 0, 12, 0));
        setTop(top);

        TableView<DownloadItem> table = new TableView<>(manager.items());
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Nothing downloading. Tick some books and press Continue."));

        TableColumn<DownloadItem, String> title = new TableColumn<>("Book");
        title.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().candidate().requested().title()));
        title.setPrefWidth(220);
        TableColumn<DownloadItem, String> format = new TableColumn<>("Format");
        format.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().candidate().variant()));
        format.setPrefWidth(200);
        TableColumn<DownloadItem, String> source = new TableColumn<>("Source");
        source.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().candidate().source()));
        source.setPrefWidth(120);
        TableColumn<DownloadItem, Double> progress = new TableColumn<>("Progress");
        progress.setCellValueFactory(c -> c.getValue().progressProperty().asObject());
        progress.setCellFactory(ProgressBarTableCell.forTableColumn());
        progress.setPrefWidth(140);
        TableColumn<DownloadItem, String> status = new TableColumn<>("Status");
        status.setCellValueFactory(c -> Bindings.createStringBinding(() -> {
            DownloadItem i = c.getValue();
            String msg = i.messageProperty().get();
            return i.getStatus() + (msg.isEmpty() ? "" : " — " + msg);
        }, c.getValue().statusProperty(), c.getValue().messageProperty()));
        status.setPrefWidth(200);
        TableColumn<DownloadItem, String> file = new TableColumn<>("File");
        file.setCellValueFactory(c -> Bindings.createStringBinding(() -> {
            Path p = c.getValue().fileProperty().get();
            return p == null ? "" : p.getFileName().toString();
        }, c.getValue().fileProperty()));
        file.setPrefWidth(220);
        table.getColumns().addAll(List.of(title, format, source, progress, status, file));

        table.setRowFactory(tv -> {
            TableRow<DownloadItem> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty() && row.getItem().fileProperty().get() != null) {
                    open.accept(row.getItem().fileProperty().get().toUri().toString());
                }
            });
            return row;
        });
        setCenter(table);

        var selection = table.getSelectionModel().getSelectedItems();
        Button back = new Button("Back");
        back.setOnAction(e -> onBack.run());
        Button cancel = new Button("Cancel");
        cancel.disableProperty().bind(Bindings.isEmpty(selection));
        cancel.setOnAction(e -> List.copyOf(selection).forEach(manager::cancel));
        Button retry = new Button("Retry");
        retry.disableProperty().bind(Bindings.isEmpty(selection));
        retry.setOnAction(e -> List.copyOf(selection).forEach(manager::retry));
        Button clear = new Button("Clear finished");
        clear.setOnAction(e -> manager.clearFinished());
        Button openFolder = new Button("Open folder");
        openFolder.setOnAction(e -> open.accept(folder.get().toUri().toString()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bottom = new HBox(8, back, spacer, cancel, retry, clear, openFolder);
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.setPadding(new Insets(12, 0, 0, 0));
        setBottom(bottom);
    }
}
