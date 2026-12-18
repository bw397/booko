package com.github.bw397.booko.source;

import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.BookInfo;

import java.io.IOException;
import java.util.List;

/** A site that can be searched for books. Implementations must be thread-safe. */
public interface BookSource {

    /** Short display name, e.g. "Open Library". */
    String name();

    /** Finds the best few matches for a free-text title (or series name) query, best first. */
    List<BookInfo> lookup(String titleQuery, int limit) throws IOException, InterruptedException;

    /**
     * Finds popular books tagged with the given subject, aimed at the given audience.
     *
     * @param subject  subject or genre, as reported by {@link BookInfo#subjects()} of any source
     * @param audience the audience the results should be aimed at
     * @param limit    maximum number of results
     */
    List<BookInfo> bySubject(String subject, Audience audience, int limit) throws IOException, InterruptedException;
}
