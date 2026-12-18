package com.github.bw397.booko.service;

import com.github.bw397.booko.model.Audience;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AudienceClassifierTest {

    @Test
    void untaggedBooksAreAdult() {
        assertEquals(Set.of(Audience.ADULT), AudienceClassifier.classify(List.of("Fantasy", "Dragons")));
    }

    @Test
    void readingLevelsMapToAudiences() {
        assertEquals(Set.of(Audience.CHILDREN), AudienceClassifier.classify(List.of("Reading Level-Grade 2")));
        assertEquals(Set.of(Audience.MIDDLE_GRADE), AudienceClassifier.classify(List.of("Reading Level-Grade 5")));
        assertEquals(Set.of(Audience.YOUNG_ADULT), AudienceClassifier.classify(List.of("Reading Level-Grade 11")));
    }

    @Test
    void markersCombine() {
        assertEquals(Set.of(Audience.MIDDLE_GRADE, Audience.YOUNG_ADULT),
                AudienceClassifier.classify(List.of("Juvenile fiction", "Teen & Young Adult literature")));
        assertEquals(Set.of(Audience.CHILDREN), AudienceClassifier.classify(List.of("Picture books")));
    }

    @Test
    void flagsMatureContent() {
        assertTrue(AudienceClassifier.isMature(List.of("Romance", "Erotic fiction")));
        assertFalse(AudienceClassifier.isMature(List.of("Romance", "Friendship")));
    }

    @Test
    void ageBands() {
        assertEquals(Audience.CHILDREN, Audience.forAge(6));
        assertEquals(Audience.MIDDLE_GRADE, Audience.forAge(10));
        assertEquals(Audience.YOUNG_ADULT, Audience.forAge(14));
        assertEquals(Audience.ADULT, Audience.forAge(30));
        assertFalse(Audience.suitableForAge(10).contains(Audience.ADULT));
        assertFalse(Audience.suitableForAge(10).contains(Audience.YOUNG_ADULT));
    }
}
