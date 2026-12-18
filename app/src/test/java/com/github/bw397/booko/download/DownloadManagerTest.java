package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Downloads from a local HTTP server into a temp folder. */
class DownloadManagerTest {

    @TempDir
    Path dir;
    private HttpServer server;
    private DownloadManager manager;
    private final byte[] body = new byte[300_000];
    /** Holds /slow responses until released. */
    private final CountDownLatch release = new CountDownLatch(1);

    @BeforeEach
    void start() throws Exception {
        for (int i = 0; i < body.length; i++) body[i] = (byte) i;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/book.epub", ex -> {
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(body);
            }
        });
        server.createContext("/missing", ex -> {
            ex.sendResponseHeaders(404, -1);
            ex.close();
        });
        server.createContext("/slow", ex -> {
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(body, 0, 70_000);
                out.flush();
                release.await(10, TimeUnit.SECONDS);
                out.write(body, 70_000, body.length - 70_000);
            } catch (InterruptedException | java.io.IOException ignored) {
                // client went away
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        // State changes applied synchronously: fine for a test that only reads from one thread at a time.
        manager = new DownloadManager(Runnable::run, () -> dir);
    }

    @AfterEach
    void stop() {
        release.countDown();
        manager.close();
        server.stop(0);
    }

    private DownloadCandidate candidate(String path, String title) {
        BookInfo book = new BookInfo("Test", "1", title, List.of("A. Writer"), null, List.of(), null, 0, 0, null,
                true);
        return new DownloadCandidate(book, "Test", title, "A. Writer", Format.EPUB, "EPUB", 1, body.length,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path), "epub", null);
    }

    private static void await(DownloadItem item, DownloadItem.Status status) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        while (item.getStatus() != status) {
            if (System.currentTimeMillis() > deadline) fail("still " + item.getStatus() + ": " + item.messageProperty().get());
            Thread.sleep(20);
        }
    }

    @Test
    void downloadsToNamedFile() throws Exception {
        DownloadItem item = manager.add(candidate("/book.epub", "My Book: Part 1?"));
        await(item, DownloadItem.Status.DONE);

        Path file = dir.resolve("My Book Part 1 - A. Writer.epub");
        assertEquals(file, item.fileProperty().get());
        assertArrayEquals(body, Files.readAllBytes(file));
        assertEquals(1.0, item.progressProperty().get());
        try (var files = Files.list(dir)) {
            assertEquals(1, files.count(), "no .part file left behind");
        }
    }

    @Test
    void sameNameGetsNumberedAndSameUrlIsNotQueuedTwice() throws Exception {
        DownloadItem first = manager.add(candidate("/book.epub", "Twin"));
        assertSame(first, manager.add(candidate("/book.epub", "Twin")));
        await(first, DownloadItem.Status.DONE);

        DownloadItem second = manager.add(candidate("/book.epub?again", "Twin"));
        await(second, DownloadItem.Status.DONE);
        assertEquals("Twin - A. Writer (2).epub", second.fileProperty().get().getFileName().toString());
        assertEquals(2, manager.items().size());
    }

    @Test
    void httpErrorsFailAndCanBeRetried() throws Exception {
        DownloadItem item = manager.add(candidate("/missing", "Nope"));
        await(item, DownloadItem.Status.FAILED);
        assertTrue(item.messageProperty().get().contains("404"));

        manager.retry(item);
        await(item, DownloadItem.Status.FAILED);
        try (var files = Files.list(dir)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void cancelStopsARunningDownloadAndCleansUp() throws Exception {
        DownloadItem item = manager.add(candidate("/slow", "Slow"));
        long deadline = System.currentTimeMillis() + 10_000;
        while (item.progressProperty().get() <= 0 && System.currentTimeMillis() < deadline) Thread.sleep(20);

        manager.cancel(item);
        release.countDown();
        await(item, DownloadItem.Status.CANCELLED);
        try (var files = Files.list(dir)) {
            assertEquals(0, files.count());
        }

        manager.clearFinished();
        assertTrue(manager.items().isEmpty());
    }
}
