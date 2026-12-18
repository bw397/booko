package com.github.bw397.booko.model;

import java.util.List;

/**
 * A book (work) as reported by one source.
 *
 * @param source       name of the source it came from
 * @param id           source-specific identifier
 * @param title        title
 * @param authors      author names
 * @param year         first publication year, or null
 * @param subjects     subject / genre tags
 * @param rating       average rating out of 5, or null
 * @param ratingsCount number of ratings
 * @param popularity   source-specific popularity signal (e.g. reading-log count); 0 if unknown
 * @param url          a page for the book a person can open
 * @param freeEbook    whether the source knows of a free, legal (e.g. public-domain) ebook of it
 */
public record BookInfo(
        String source,
        String id,
        String title,
        List<String> authors,
        Integer year,
        List<String> subjects,
        Double rating,
        int ratingsCount,
        int popularity,
        String url,
        boolean freeEbook) {

    public BookInfo {
        authors = authors == null ? List.of() : List.copyOf(authors);
        subjects = subjects == null ? List.of() : List.copyOf(subjects);
    }

    public String authorLine() {
        return String.join(", ", authors);
    }
}
