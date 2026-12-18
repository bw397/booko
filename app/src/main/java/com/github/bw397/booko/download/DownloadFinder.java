package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Asks each enabled source for each requested book. */
public final class DownloadFinder {

    private static final Logger LOG = Logger.getLogger(DownloadFinder.class.getName());

    /**
     * What the sources had.
     *
     * @param candidates files found, per requested book, best first (books with none are absent)
     * @param notFound   books no source had
     * @param errors     human-readable descriptions of searches that failed
     */
    public record Result(Map<BookInfo, List<DownloadCandidate>> candidates, List<BookInfo> notFound,
                         List<String> errors) {
    }

    private final List<DownloadSource> sources;
    private final Format preferred;

    public DownloadFinder(List<DownloadSource> sources, Format preferred) {
        this.sources = List.copyOf(sources);
        this.preferred = preferred;
    }

    public Result find(List<BookInfo> books, Consumer<String> progress) throws InterruptedException {
        Map<BookInfo, List<DownloadCandidate>> found = new LinkedHashMap<>();
        List<BookInfo> notFound = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int n = 0;
        for (BookInfo book : books) {
            n++;
            List<DownloadCandidate> files = new ArrayList<>();
            for (DownloadSource source : sources) {
                progress.accept("Searching " + source.name() + " for \"" + book.title() + "\" (" + n + " of "
                        + books.size() + ")…");
                try {
                    files.addAll(source.find(book));
                } catch (IOException e) {
                    LOG.log(Level.WARNING, source.name() + " search failed for " + book.title(), e);
                    errors.add(source.name() + ": " + book.title() + " (" + e.getMessage() + ")");
                }
            }
            if (files.isEmpty()) {
                notFound.add(book);
            } else {
                files.sort(bestFirst());
                found.put(book, files);
            }
        }
        return new Result(found, notFound, errors);
    }

    /** Preferred format first, then the source's own quality ranking, then by source order. */
    public Comparator<DownloadCandidate> bestFirst() {
        return Comparator.comparing((DownloadCandidate c) -> c.format() != preferred)
                .thenComparing(DownloadCandidate::format)
                .thenComparing(Comparator.comparingInt(DownloadCandidate::quality).reversed());
    }
}
