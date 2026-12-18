package com.github.bw397.booko.service;

import com.github.bw397.booko.model.Audience;
import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.model.Gender;
import com.github.bw397.booko.model.ReaderProfile;
import com.github.bw397.booko.model.Recommendation;
import com.github.bw397.booko.source.BookSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecommendationServiceTest {

    private static BookInfo book(String title, String author, int popularity, String... subjects) {
        return new BookInfo("Fake", title, title, List.of(author), 2000, List.of(subjects), 4.0, 10, popularity,
                null, false);
    }

    /** Returns canned books: lookup by title, bySubject by subject. */
    private record FakeSource(Map<String, BookInfo> byTitle, Map<String, List<BookInfo>> bySubject)
            implements BookSource {
        @Override
        public String name() {
            return "Fake";
        }

        @Override
        public List<BookInfo> lookup(String q, int limit) {
            return byTitle.containsKey(q) ? List.of(byTitle.get(q)) : List.of();
        }

        @Override
        public List<BookInfo> bySubject(String subject, Audience audience, int limit) {
            return bySubject.getOrDefault(subject, List.of());
        }
    }

    private final BookInfo hobbit = book("The Hobbit", "J.R.R. Tolkien", 5000,
            "Fantasy", "Dragons", "Quests", "Juvenile fiction");
    private final BookInfo eragon = book("Eragon", "Christopher Paolini", 1600,
            "Fantasy", "Dragons", "Juvenile fiction");
    private final BookInfo eldest = book("Eldest", "Christopher Paolini", 600,
            "Fantasy", "Dragons", "Juvenile fiction");
    private final BookInfo brisingr = book("Brisingr", "Christopher Paolini", 500,
            "Fantasy", "Dragons", "Juvenile fiction");
    private final BookInfo silmarillion = book("The Silmarillion", "J.R.R. Tolkien", 3000, "Fantasy", "Elves");
    private final BookInfo grownUp = book("Grimdark Saga", "Some Author", 9000, "Fantasy", "Dragons", "War");
    private final BookInfo unrelated = book("Cookbook", "Chef", 9000, "Cooking", "Juvenile fiction");

    private List<Recommendation> run(int age) throws Exception {
        FakeSource source = new FakeSource(
                Map.of("hobbit", hobbit),
                Map.of("fantasy", List.of(hobbit, eragon, eldest, brisingr, silmarillion, grownUp, unrelated),
                        "dragons", List.of(eragon, grownUp)));
        return new RecommendationService(List.of(source))
                .recommend(new ReaderProfile(age, Gender.UNSPECIFIED, List.of("hobbit")), msg -> { });
    }

    private static List<String> titles(List<Recommendation> recs) {
        List<String> out = new ArrayList<>();
        recs.forEach(r -> out.add(r.book().title()));
        return out;
    }

    @Test
    void excludesFavouritesAndTheirAuthors() throws Exception {
        List<String> titles = titles(run(10));
        assertFalse(titles.contains("The Hobbit"));
        assertFalse(titles.contains("The Silmarillion"));
    }

    @Test
    void childrenDontGetAdultBooks() throws Exception {
        assertFalse(titles(run(10)).contains("Grimdark Saga"));
        assertTrue(titles(run(30)).contains("Grimdark Saga"));
    }

    @Test
    void dropsBooksSharingNoSubjects() throws Exception {
        assertFalse(titles(run(10)).contains("Cookbook"));
    }

    @Test
    void capsBooksPerAuthorAndExplains() throws Exception {
        List<Recommendation> recs = run(10);
        assertEquals(List.of("Eragon", "Eldest"), titles(recs));
        assertEquals("Like hobbit: fantasy, dragons", recs.getFirst().reason());
    }

    @Test
    void authorKeyIgnoresMiddleNamesAndPunctuation() {
        assertEquals(RecommendationService.authorKey("Tui T. Sutherland"), RecommendationService.authorKey("Tui Sutherland"));
        assertEquals(RecommendationService.authorKey("J.R.R. Tolkien"), RecommendationService.authorKey("J. R. R. Tolkien"));
        assertNotEquals(RecommendationService.authorKey("Tui Sutherland"), RecommendationService.authorKey("Kathleen Sutherland"));
    }
}
