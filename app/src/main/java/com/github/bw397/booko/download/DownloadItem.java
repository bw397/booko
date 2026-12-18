package com.github.bw397.booko.download;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.nio.file.Path;
import java.util.concurrent.Future;

/** One entry in the download manager. Properties change on the manager's UI executor only. */
public final class DownloadItem {

    public enum Status {
        QUEUED("Queued"), DOWNLOADING("Downloading"), DONE("Done"), FAILED("Failed"), CANCELLED("Cancelled");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public boolean isFinished() {
            return this == DONE || this == FAILED || this == CANCELLED;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final DownloadCandidate candidate;
    final ObjectProperty<Status> status = new SimpleObjectProperty<>(Status.QUEUED);
    /** 0..1, or -1 while the size is unknown. */
    final DoubleProperty progress = new SimpleDoubleProperty(0);
    final StringProperty message = new SimpleStringProperty("");
    final ObjectProperty<Path> file = new SimpleObjectProperty<>();

    volatile boolean cancelRequested;
    /** Set by the worker before it checks {@link #cancelRequested}. */
    volatile boolean started;
    volatile Future<?> job;

    DownloadItem(DownloadCandidate candidate) {
        this.candidate = candidate;
    }

    public DownloadCandidate candidate() {
        return candidate;
    }

    public ReadOnlyObjectProperty<Status> statusProperty() {
        return status;
    }

    public Status getStatus() {
        return status.get();
    }

    public ReadOnlyDoubleProperty progressProperty() {
        return progress;
    }

    public ReadOnlyStringProperty messageProperty() {
        return message;
    }

    public ReadOnlyObjectProperty<Path> fileProperty() {
        return file;
    }
}
