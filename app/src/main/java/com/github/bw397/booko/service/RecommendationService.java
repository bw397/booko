package com.github.bw397.booko.service;

import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.model.ReaderProfile;
import com.github.bw397.booko.model.Recommendation;
import com.github.bw397.booko.source.BookSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Turns a reader profile into a ranked list of suggestions: looks up the reader's favourites, searches every
 * source for popular books sharing their subjects, drops unsuitable ones and ranks the rest by overlap.
 */
public final class RecommendationService {

    private static final Logger LOG = Logger.getLogger(RecommendationService.class.getName());

    static final int SUBJECTS_PER_FAVOURITE = 4;
    static final int RESULTS_PER_SUBJECT = 30;
    static final int MAX_PER_AUTHOR = 2;
    static final int MAX_RESULTS = 50;
    /** Concurrent requests; Open Library asks clients to stay at a few requests per second. */
    private static final int PARALLELISM = 3;

    private final List<BookSource> sources;

    public RecommendationService(List<BookSource> sources) {
        if (sources.isEmpty()) throw new IllegalArgumentException("need at least one source");
        this.sources = List.copyOf(sources);
    }

    /** A favourite as typed by the user, and the book it was resolved to. */
    record Favourite(String query, BookInfo book, Set<String> subjects) {
    }

    public List<Recommendation> recommend(ReaderProfile profile, Consumer<String> progress)
            throws IOException, InterruptedException {
        try (ExecutorService pool = Executors.newFixedThreadPool(PARALLELISM)) {
            List<Favourite> favourites = resolveFavourites(profile, progress);
            progress.accept("Searching for similar books…");
            List<BookInfo> candidates = gatherCandidates(profile, favourites, pool);
            progress.accept("Ranking " + candidates.size() + " candidates…");
            return rank(profile, favourites, candidates);
        }
    }

    static final int LOOKUP_CANDIDATES = 8;

    private List<Favourite> resolveFavourites(ReaderProfile profile, Consumer<String> progress)
            throws IOException, InterruptedException {
        List<Favourite> favourites = new ArrayList<>();
        for (String query : profile.favourites()) {
            progress.accept("Looking up \"" + query + "\"…");
            Optional<BookInfo> found = lookupAnywhere(query, profile);
            if (found.isEmpty()) {
                LOG.warning("No match for favourite: " + query);
                continue;
            }
            BookInfo book = found.get();
            favourites.add(new Favourite(query, book, Subjects.useful(book.subjects())));
        }
        if (favourites.isEmpty()) {
            throw new IOException("Couldn't find any of the favourite books on " + sourceNames());
        }
        return favourites;
    }

    /**
     * Picks which book the user meant. Titles are ambiguous ("Wings of Fire" is both a children's dragon series and
     * an autobiography), so prefer hits written for the reader's age, then the most widely read.
     */
    private Optional<BookInfo> lookupAnywhere(String query, ReaderProfile profile) throws InterruptedException {
        Set<Audience> suitable = Audience.suitableForAge(profile.age());
        Comparator<BookInfo> preference = Comparator
                .comparing((BookInfo b) -> AudienceClassifier.classify(b.subjects()).stream()
                        .anyMatch(suitable::contains))
                .thenComparingInt(BookInfo::popularity);
        for (BookSource source : sources) {
            try {
                Optional<BookInfo> hit = source.lookup(query, LOOKUP_CANDIDATES).stream()
                        .filter(b -> !b.subjects().isEmpty())
                        .max(preference);
                if (hit.isPresent()) return hit;
            } catch (IOException e) {
                LOG.log(Level.WARNING, source.name() + " lookup failed for " + query, e);
            }
        }
        return Optional.empty();
    }

    private List<BookInfo> gatherCandidates(ReaderProfile profile, List<Favourite> favourites, ExecutorService pool)
            throws InterruptedException {
        Audience audience = Audience.forAge(profile.age());
        List<Future<List<BookInfo>>> futures = new ArrayList<>();
        for (Favourite fav : favourites) {
            for (String subject : Subjects.searchable(fav.subjects(), SUBJECTS_PER_FAVOURITE)) {
                for (BookSource source : sources) {
                    futures.add(pool.submit(() -> source.bySubject(subject, audience, RESULTS_PER_SUBJECT)));
                }
            }
        }
        List<BookInfo> all = new ArrayList<>();
        int failures = 0;
        for (Future<List<BookInfo>> f : futures) {
            try {
                all.addAll(f.get());
            } catch (ExecutionException e) {
                failures++;
                LOG.log(Level.WARNING, "Subject search failed", e.getCause());
            }
        }
        if (failures > 0) LOG.warning(failures + " of " + futures.size() + " searches failed");
        return all;
    }

    List<Recommendation> rank(ReaderProfile profile, List<Favourite> favourites, List<BookInfo> candidates) {
        Set<Audience> suitable = Audience.suitableForAge(profile.age());
        Audience preferred = Audience.forAge(profile.age());
        Audience oldestSuitable = suitable.stream().max(Comparator.naturalOrder()).orElseThrow();
        Set<String> favouriteAuthors = favourites.stream()
                .flatMap(f -> f.book().authors().stream()).map(RecommendationService::authorKey)
                .collect(Collectors.toSet());
        Set<String> favouriteTitles = favourites.stream()
                .flatMap(f -> java.util.stream.Stream.of(f.query(), f.book().title())).map(RecommendationService::key)
                .collect(Collectors.toSet());

        Map<String, BookInfo> unique = new LinkedHashMap<>();
        for (BookInfo b : candidates) {
            unique.merge(dedupeKey(b), b, (x, y) -> x.popularity() >= y.popularity() ? x : y);
        }

        List<Recommendation> scored = new ArrayList<>();
        for (BookInfo book : unique.values()) {
            if (book.authors().stream().map(RecommendationService::authorKey).anyMatch(favouriteAuthors::contains)) {
                continue;
            }
            String title = key(book.title());
            if (favouriteTitles.stream().anyMatch(title::contains)) continue;

            Set<Audience> audiences = AudienceClassifier.classify(book.subjects());
            if (audiences.stream().noneMatch(suitable::contains)) continue;
            if (profile.age() < 18 && AudienceClassifier.isMature(book.subjects())) continue;

            Set<String> subjects = Subjects.useful(book.subjects());
            Favourite best = null;
            List<String> bestShared = List.of();
            int totalShared = 0;
            for (Favourite fav : favourites) {
                List<String> shared = subjects.stream().filter(fav.subjects()::contains).toList();
                totalShared += shared.size();
                if (shared.size() > bestShared.size()) {
                    best = fav;
                    bestShared = shared;
                }
            }
            if (best == null) continue;

            double score = 2.0 * bestShared.size()
                    + 0.5 * (totalShared - bestShared.size())
                    + Math.log10(1 + book.popularity())
                    + (book.rating() != null && book.ratingsCount() >= 5 ? book.rating() - 3.5 : 0)
                    + (audiences.contains(preferred) ? 1.0 : 0)
                    // Also tagged for older readers (YA books are often tagged "juvenile" too): rank lower.
                    - (audiences.stream().anyMatch(a -> a.compareTo(oldestSuitable) > 0) ? 3.0 : 0);
            String reason = "Like " + best.query() + ": "
                    + String.join(", ", bestShared.subList(0, Math.min(3, bestShared.size())));
            scored.add(new Recommendation(book, audiences, reason, score));
        }

        scored.sort(Comparator.comparingDouble(Recommendation::score).reversed());
        Map<String, Integer> perAuthor = new HashMap<>();
        List<Recommendation> result = new ArrayList<>();
        for (Recommendation r : scored) {
            String author = r.book().authors().isEmpty() ? "" : authorKey(r.book().authors().getFirst());
            if (perAuthor.merge(author, 1, Integer::sum) > MAX_PER_AUTHOR) continue;
            result.add(r);
            if (result.size() == MAX_RESULTS) break;
        }
        return result;
    }

    static String dedupeKey(BookInfo b) {
        return key(b.title()) + "|" + (b.authors().isEmpty() ? "" : authorKey(b.authors().getFirst()));
    }

    /**
     * First initial plus surname, so "Tui T. Sutherland", "Tui Sutherland" and "J.R.R. Tolkien" /
     * "J. R. R. Tolkien" each compare equal.
     */
    static String authorKey(String name) {
        String[] parts = name.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+");
        List<String> tokens = java.util.Arrays.stream(parts).filter(t -> !t.isEmpty()).toList();
        if (tokens.isEmpty()) return "";
        if (tokens.size() == 1) return tokens.getFirst();
        return tokens.getFirst().charAt(0) + tokens.getLast();
    }

    /** Lower-case letters and digits only, so "The Hobbit!" and "the hobbit" compare equal. */
    static String key(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private String sourceNames() {
        return sources.stream().map(BookSource::name).collect(Collectors.joining(" or "));
    }
}
