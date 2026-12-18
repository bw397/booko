package com.github.bw397.booko.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.BookInfo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * <a href="https://openlibrary.org/dev/docs/api/search">Open Library search API</a>. Free, no key needed.
 */
public final class OpenLibrarySource implements BookSource {

    private static final String BASE = "https://openlibrary.org";
    private static final String FIELDS = "key,title,author_name,first_publish_year,subject,"
            + "ratings_average,ratings_count,readinglog_count,ebook_access";

    private final Http http = new Http();

    @Override
    public String name() {
        return "Open Library";
    }

    @Override
    public List<BookInfo> lookup(String titleQuery, int limit) throws IOException, InterruptedException {
        return search("q=" + Http.encode(titleQuery), null, limit);
    }

    @Override
    public List<BookInfo> bySubject(String subject, Audience audience, int limit)
            throws IOException, InterruptedException {
        String q = "subject:\"" + subject.replace("\"", "") + "\"";
        String audienceSubject = audienceSubject(audience);
        if (audienceSubject != null) {
            q += " AND subject:\"" + audienceSubject + "\"";
        }
        q += " AND language:eng";
        return search("q=" + Http.encode(q), "readinglog", limit);
    }

    private static String audienceSubject(Audience audience) {
        return switch (audience) {
            case CHILDREN, MIDDLE_GRADE -> "juvenile fiction";
            case YOUNG_ADULT -> "young adult";
            case ADULT -> null;
        };
    }

    private List<BookInfo> search(String query, String sort, int limit) throws IOException, InterruptedException {
        String url = BASE + "/search.json?" + query
                + "&limit=" + limit
                + "&fields=" + FIELDS
                + "&lang=en"
                + (sort != null ? "&sort=" + sort : "");
        return parse(http.getJson(url));
    }

    static List<BookInfo> parse(JsonNode root) {
        List<BookInfo> books = new ArrayList<>();
        for (JsonNode doc : root.path("docs")) {
            String key = doc.path("key").asText(null);
            String title = doc.path("title").asText(null);
            if (key == null || title == null) continue;
            books.add(new BookInfo(
                    "Open Library",
                    key,
                    title,
                    strings(doc.path("author_name")),
                    doc.hasNonNull("first_publish_year") ? doc.get("first_publish_year").asInt() : null,
                    strings(doc.path("subject")),
                    doc.hasNonNull("ratings_average") ? doc.get("ratings_average").asDouble() : null,
                    doc.path("ratings_count").asInt(0),
                    doc.path("readinglog_count").asInt(0),
                    BASE + key,
                    "public".equals(doc.path("ebook_access").asText())));
        }
        return books;
    }

    private static List<String> strings(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.asText()));
        return out;
    }
}
