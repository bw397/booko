package com.github.bw397.booko.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.BookInfo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * <a href="https://developers.google.com/books/docs/v1/using">Google Books API</a>. Requires an API key:
 * anonymous requests get no quota.
 */
public final class GoogleBooksSource implements BookSource {

    public static final String API_KEY_ENV = "GOOGLE_BOOKS_API_KEY";
    private static final String BASE = "https://www.googleapis.com/books/v1/volumes";

    private final Http http = new Http();
    private final String apiKey;

    public GoogleBooksSource(String apiKey) {
        this.apiKey = apiKey;
    }

    /** A source configured from the environment, if a key is set. */
    public static Optional<GoogleBooksSource> fromEnvironment() {
        String key = System.getenv(API_KEY_ENV);
        return key == null || key.isBlank() ? Optional.empty() : Optional.of(new GoogleBooksSource(key.strip()));
    }

    @Override
    public String name() {
        return "Google Books";
    }

    @Override
    public List<BookInfo> lookup(String titleQuery, int limit) throws IOException, InterruptedException {
        return search("intitle:" + titleQuery, limit, false);
    }

    @Override
    public List<BookInfo> bySubject(String subject, Audience audience, int limit)
            throws IOException, InterruptedException {
        return search("subject:\"" + subject.replace("\"", "") + "\"", Math.min(limit, 40),
                audience != Audience.ADULT);
    }

    private List<BookInfo> search(String q, int limit, boolean juvenileOnly) throws IOException, InterruptedException {
        String url = BASE + "?q=" + Http.encode(q)
                + "&maxResults=" + limit
                + "&printType=books&orderBy=relevance"
                + "&key=" + Http.encode(apiKey);
        List<BookInfo> books = parse(http.getJson(url));
        if (juvenileOnly) {
            books.removeIf(b -> b.subjects().stream().noneMatch(s -> s.toLowerCase().contains("juvenile")
                    || s.toLowerCase().contains("young adult")));
        }
        return books;
    }

    static List<BookInfo> parse(JsonNode root) {
        List<BookInfo> books = new ArrayList<>();
        for (JsonNode item : root.path("items")) {
            JsonNode info = item.path("volumeInfo");
            String title = info.path("title").asText(null);
            if (title == null) continue;
            List<String> authors = new ArrayList<>();
            info.path("authors").forEach(a -> authors.add(a.asText()));
            List<String> subjects = new ArrayList<>();
            // Categories look like "Juvenile Fiction / Fantasy & Magic": keep both the whole and its parts.
            info.path("categories").forEach(c -> {
                subjects.add(c.asText());
                for (String part : c.asText().split("/")) subjects.add(part.strip());
            });
            String date = info.path("publishedDate").asText("");
            Integer year = date.length() >= 4 && date.substring(0, 4).chars().allMatch(Character::isDigit)
                    ? Integer.parseInt(date.substring(0, 4)) : null;
            books.add(new BookInfo(
                    "Google Books",
                    item.path("id").asText(),
                    title,
                    authors,
                    year,
                    subjects,
                    info.hasNonNull("averageRating") ? info.get("averageRating").asDouble() : null,
                    info.path("ratingsCount").asInt(0),
                    info.path("ratingsCount").asInt(0),
                    info.path("infoLink").asText(null),
                    item.path("accessInfo").path("epub").path("isAvailable").asBoolean(false)
                            && "FREE".equals(item.path("saleInfo").path("saleability").asText())));
        }
        return books;
    }
}
