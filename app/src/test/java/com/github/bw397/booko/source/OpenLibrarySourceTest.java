package com.github.bw397.booko.source;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.bw397.booko.model.BookInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OpenLibrarySourceTest {

    @Test
    void parsesSearchResponse() throws Exception {
        String json = """
                {"numFound":2,"docs":[
                  {"author_name":["Christopher Paolini"],"first_publish_year":2000,"key":"/works/OL5819895W",
                   "title":"Eragon","subject":["Fantasy","Dragons"],"ratings_average":3.78,"ratings_count":239,
                   "readinglog_count":1651},
                  {"key":"/works/OL1W","title":"Sparse"}
                ]}""";
        List<BookInfo> books = OpenLibrarySource.parse(new ObjectMapper().readTree(json));

        assertEquals(2, books.size());
        BookInfo eragon = books.getFirst();
        assertEquals("Eragon", eragon.title());
        assertEquals(List.of("Christopher Paolini"), eragon.authors());
        assertEquals(2000, eragon.year());
        assertEquals(List.of("Fantasy", "Dragons"), eragon.subjects());
        assertEquals(1651, eragon.popularity());
        assertEquals("https://openlibrary.org/works/OL5819895W", eragon.url());

        BookInfo sparse = books.get(1);
        assertNull(sparse.year());
        assertNull(sparse.rating());
        assertTrue(sparse.authors().isEmpty());
    }
}
