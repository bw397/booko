package com.github.bw397.booko.service;

import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.model.Recommendation;
import com.github.bw397.booko.source.BookSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Plain title / author search across the book sources, for when the user knows what they want. */
public final class BookSearch {

    private static final Logger LOG = Logger.getLogger(BookSearch.class.getName());
    static final int RESULTS_PER_SOURCE = 25;

    private final List<BookSource> sources;

    public BookSearch(List<BookSource> sources) {
        this.sources = List.copyOf(sources);
    }

    /**
     * Results from every source in source order, without duplicates (same title and first author).
     *
     * @throws IOException if every source failed
     */
    public List<Recommendation> search(String query) throws IOException, InterruptedException {
        Map<String, Recommendation> unique = new LinkedHashMap<>();
        List<IOException> failures = new ArrayList<>();
        for (BookSource source : sources) {
            try {
                for (BookInfo book : source.lookup(query, RESULTS_PER_SOURCE)) {
                    unique.putIfAbsent(RecommendationService.dedupeKey(book), new Recommendation(book,
                            AudienceClassifier.classify(book.subjects()), "", 0));
                }
            } catch (IOException e) {
                LOG.log(Level.WARNING, source.name() + " search failed for " + query, e);
                failures.add(e);
            }
        }
        if (failures.size() == sources.size() && !sources.isEmpty()) {
            throw failures.getFirst();
        }
        return new ArrayList<>(unique.values());
    }
}
