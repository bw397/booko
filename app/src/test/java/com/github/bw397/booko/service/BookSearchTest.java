package com.github.bw397.booko.service;

import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.model.Recommendation;
import com.github.bw397.booko.source.BookSource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BookSearchTest {

    private static BookInfo book(String source, String title, String author, String... subjects) {
        return new BookInfo(source, title, title, List.of(author), null, List.of(subjects), null, 0, 0, null, false);
    }

    private static BookSource source(String name, List<BookInfo> results) {
        return new BookSource() {
            public String name() { return name; }
            public List<BookInfo> lookup(String q, int limit) { return results; }
            public List<BookInfo> bySubject(String s, Audience a, int limit) { return List.of(); }
        };
    }

    private static BookSource failing() {
        return new BookSource() {
            public String name() { return "Broken"; }
            public List<BookInfo> lookup(String q, int limit) throws IOException { throw new IOException("down"); }
            public List<BookInfo> bySubject(String s, Audience a, int limit) { return List.of(); }
        };
    }

    @Test
    void mergesSourcesWithoutDuplicates() throws Exception {
        BookSearch search = new BookSearch(List.of(
                source("A", List.of(book("A", "Treasure Island", "Robert Louis Stevenson", "Juvenile fiction"))),
                source("B", List.of(book("B", "Treasure Island!", "R. L. Stevenson"),
                        book("B", "Kidnapped", "Robert Louis Stevenson")))));

        List<Recommendation> results = search.search("stevenson");
        assertEquals(List.of("A", "B"), results.stream().map(r -> r.book().source()).toList());
        assertEquals(List.of("Treasure Island", "Kidnapped"), results.stream().map(r -> r.book().title()).toList());
        assertEquals(Set.of(Audience.MIDDLE_GRADE), results.getFirst().audiences());
    }

    @Test
    void oneFailingSourceIsTolerated() throws Exception {
        BookSearch search = new BookSearch(List.of(failing(), source("A", List.of(book("A", "Kidnapped", "Stevenson")))));
        assertEquals(1, search.search("kidnapped").size());
    }

    @Test
    void allSourcesFailingIsAnError() {
        assertThrows(IOException.class, () -> new BookSearch(List.of(failing())).search("x"));
    }
}
