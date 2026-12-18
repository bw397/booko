package com.github.bw397.booko.ui;

import com.github.bw397.booko.download.DownloadSource;
import com.github.bw397.booko.download.Format;
import com.github.bw397.booko.settings.Settings;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Which sites to download from, where to save, and which format to prefer. */
public final class PreferencesDialog extends Dialog<Settings> {

    public PreferencesDialog(Window owner, Settings current, List<DownloadSource> sources) {
        initOwner(owner);
        setTitle("Preferences");
        setHeaderText(null);

        Label sourcesHeading = heading("Download from");
        VBox sourceBoxes = new VBox(10);
        Map<DownloadSource, CheckBox> checks = new LinkedHashMap<>();
        for (DownloadSource source : sources) {
            CheckBox box = new CheckBox(source.name());
            box.setSelected(current.isEnabled(source.id()));
            Label description = new Label(source.description());
            description.setStyle("-fx-text-fill: -fx-mid-text-color; -fx-font-size: 0.9em;");
            description.setPadding(new Insets(0, 0, 0, 26));
            sourceBoxes.getChildren().add(new VBox(2, box, description));
            checks.put(source, box);
        }

        Label folderHeading = heading("Save downloads in");
        TextField folder = new TextField(current.downloadDirectory());
        HBox.setHgrow(folder, Priority.ALWAYS);
        Button browse = new Button("Browse…");
        browse.setOnAction(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            File start = new File(folder.getText());
            if (start.isDirectory()) chooser.setInitialDirectory(start);
            File chosen = chooser.showDialog(getDialogPane().getScene().getWindow());
            if (chosen != null) folder.setText(chosen.getAbsolutePath());
        });

        Label formatHeading = heading("Preferred format");
        ComboBox<Format> format = new ComboBox<>();
        format.getItems().setAll(Format.values());
        format.setValue(current.preferredFormat());

        VBox content = new VBox(10,
                sourcesHeading, sourceBoxes,
                folderHeading, new HBox(8, folder, browse),
                formatHeading, format);
        content.setPadding(new Insets(16));
        content.setPrefWidth(520);
        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        setResultConverter(button -> {
            if (button != ButtonType.OK) return null;
            Set<String> disabled = checks.entrySet().stream()
                    .filter(e -> !e.getValue().isSelected())
                    .map(e -> e.getKey().id())
                    .collect(Collectors.toCollection(java.util.HashSet::new));
            // Keep the off-switch of sources this build doesn't know about.
            current.disabledSources().stream()
                    .filter(id -> sources.stream().noneMatch(s -> s.id().equals(id)))
                    .forEach(disabled::add);
            return new Settings(disabled, folder.getText().strip(), format.getValue());
        });
    }

    private static Label heading(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold;");
        label.setPadding(new Insets(6, 0, 0, 0));
        return label;
    }
}
