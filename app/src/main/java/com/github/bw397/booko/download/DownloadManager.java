package com.github.bw397.booko.download;

import com.github.bw397.booko.source.Http;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Downloads files in the background, a few at a time, into the download folder. {@link #items()} and every item's
 * properties are only changed through {@code ui} (the JavaFX thread in the app), so the UI can bind to them.
 */
public final class DownloadManager implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(DownloadManager.class.getName());
    private static final int PARALLEL_DOWNLOADS = 2;
    private static final long PROGRESS_INTERVAL_NANOS = 100_000_000;

    private final ObservableList<DownloadItem> items = FXCollections.observableArrayList();
    private final HttpClient client = Http.newClient();
    private final ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_DOWNLOADS, r -> {
        Thread t = new Thread(r, "download");
        t.setDaemon(true);
        return t;
    });
    private final Executor ui;
    private final Supplier<Path> directory;
    /** Target files claimed by downloads in progress, so two never pick the same name. */
    private final Set<Path> reserved = new HashSet<>();

    /**
     * @param ui        runs state changes; must be the thread that reads {@link #items()}
     * @param directory where to save files, read when each download starts
     */
    public DownloadManager(Executor ui, Supplier<Path> directory) {
        this.ui = ui;
        this.directory = directory;
    }

    public ObservableList<DownloadItem> items() {
        return items;
    }

    /** Queues a download. Call on the UI thread. Returns the existing item if this URL is already listed. */
    public DownloadItem add(DownloadCandidate candidate) {
        for (DownloadItem existing : items) {
            if (existing.candidate().url().equals(candidate.url())) {
                if (existing.getStatus() == DownloadItem.Status.FAILED
                        || existing.getStatus() == DownloadItem.Status.CANCELLED) {
                    retry(existing);
                }
                return existing;
            }
        }
        DownloadItem item = new DownloadItem(candidate);
        items.add(item);
        submit(item);
        return item;
    }

    /** Stops a queued or running download. Call on the UI thread. */
    public void cancel(DownloadItem item) {
        if (item.getStatus().isFinished()) return;
        // Flag first, then check started; the worker sets started, then checks the flag. So either the worker
        // sees the flag and stops itself, or it hasn't started and never will.
        item.cancelRequested = true;
        java.util.concurrent.Future<?> job = item.job;
        if (!item.started && job != null) {
            job.cancel(false);
            item.status.set(DownloadItem.Status.CANCELLED);
            item.message.set("");
        }
    }

    /** Requeues a failed or cancelled download. Call on the UI thread. */
    public void retry(DownloadItem item) {
        if (item.getStatus() != DownloadItem.Status.FAILED && item.getStatus() != DownloadItem.Status.CANCELLED) {
            return;
        }
        submit(item);
    }

    /** Removes finished downloads from the list (files are kept). Call on the UI thread. */
    public void clearFinished() {
        items.removeIf(i -> i.getStatus().isFinished());
    }

    private void submit(DownloadItem item) {
        item.cancelRequested = false;
        item.started = false;
        item.status.set(DownloadItem.Status.QUEUED);
        item.progress.set(0);
        item.message.set("");
        item.job = pool.submit(() -> download(item));
    }

    private void download(DownloadItem item) {
        DownloadCandidate c = item.candidate();
        Path target = null;
        Path part = null;
        item.started = true;
        try {
            if (item.cancelRequested) throw new CancellationException();
            ui.execute(() -> {
                item.status.set(DownloadItem.Status.DOWNLOADING);
                item.progress.set(c.sizeBytes() > 0 ? 0 : -1);
            });

            HttpRequest request = HttpRequest.newBuilder(c.url())
                    .header("User-Agent", Http.USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                if (response.statusCode() != 200) {
                    throw new IOException("server answered HTTP " + response.statusCode());
                }
                long total = response.headers().firstValueAsLong("Content-Length").orElse(c.sizeBytes());

                Path dir = directory.get();
                Files.createDirectories(dir);
                target = reserve(dir, fileName(c));
                part = target.resolveSibling(target.getFileName() + ".part");

                try (OutputStream out = Files.newOutputStream(part)) {
                    copy(in, out, total, item);
                }
            }
            move(part, target);
            Path saved = target;
            long size = Files.size(saved);
            ui.execute(() -> {
                item.status.set(DownloadItem.Status.DONE);
                item.progress.set(1);
                item.file.set(saved);
                item.message.set(humanSize(size));
            });
        } catch (CancellationException e) {
            deleteQuietly(part);
            ui.execute(() -> {
                item.status.set(DownloadItem.Status.CANCELLED);
                item.message.set("");
            });
        } catch (InterruptedException e) {
            deleteQuietly(part);
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Download failed: " + c.url(), e);
            deleteQuietly(part);
            String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            ui.execute(() -> {
                item.status.set(DownloadItem.Status.FAILED);
                item.message.set(why);
            });
        } finally {
            release(target);
        }
    }

    private void copy(InputStream in, OutputStream out, long total, DownloadItem item) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long done = 0;
        long lastUpdate = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (item.cancelRequested) throw new CancellationException();
            out.write(buffer, 0, n);
            done += n;
            long now = System.nanoTime();
            if (now - lastUpdate > PROGRESS_INTERVAL_NANOS) {
                lastUpdate = now;
                double fraction = total > 0 ? Math.min(1.0, (double) done / total) : -1;
                String text = humanSize(done) + (total > 0 ? " of " + humanSize(total) : "");
                ui.execute(() -> {
                    item.progress.set(fraction);
                    item.message.set(text);
                });
            }
        }
    }

    /** "Title - Author.ext", made safe for every common file system. */
    static String fileName(DownloadCandidate c) {
        String author = c.requested().authors().isEmpty() ? c.author() : c.requested().authors().getFirst();
        String base = c.requested().title() + (author == null || author.isBlank() ? "" : " - " + author);
        base = base.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").replaceAll("\\s+", " ").strip();
        if (base.length() > 150) base = base.substring(0, 150).strip();
        if (base.isEmpty()) base = "book";
        return base + "." + c.extension();
    }

    private synchronized Path reserve(Path dir, String name) {
        int dot = name.lastIndexOf('.');
        String stem = name.substring(0, dot);
        String ext = name.substring(dot);
        Path candidate = dir.resolve(name);
        for (int i = 2; Files.exists(candidate) || reserved.contains(candidate); i++) {
            candidate = dir.resolve(stem + " (" + i + ")" + ext);
        }
        reserved.add(candidate);
        return candidate;
    }

    private synchronized void release(Path target) {
        if (target != null) reserved.remove(target);
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to);
        }
    }

    private static void deleteQuietly(Path p) {
        if (p == null) return;
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            LOG.log(Level.FINE, "Couldn't delete " + p, e);
        }
    }

    public static String humanSize(long bytes) {
        if (bytes < 0) return "";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
    }

    @Override
    public void close() {
        items.forEach(i -> i.cancelRequested = true);
        pool.shutdownNow();
    }
}
