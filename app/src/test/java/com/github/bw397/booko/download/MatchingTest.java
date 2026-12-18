package com.github.bw397.booko.download;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MatchingTest {

    @Test
    void mainTitleDropsSubtitlesAndCombinedVolumes() {
        assertEquals("Alice's Adventures in Wonderland",
                Matching.mainTitle("Alice's Adventures in Wonderland / Through the Looking-Glass"));
        assertEquals("Peter Pan", Matching.mainTitle("Peter Pan: or the Boy Who Wouldn't Grow Up"));
        assertEquals("Treasure Island", Matching.mainTitle("Treasure Island (Illustrated)"));
    }

    @Test
    void titlesMatchIgnoringArticlesAndCase() {
        assertTrue(Matching.titlesMatch("The Wonderful Wizard of Oz", "Wonderful Wizard of Oz"));
        assertTrue(Matching.titlesMatch("Alice's Adventures in Wonderland", "Alices adventures in wonderland"));
        assertTrue(Matching.titlesMatch("Peter Pan", "Peter Pan"));
    }

    @Test
    void differentBooksDontMatch() {
        assertFalse(Matching.titlesMatch("The Wonderful Wizard of Oz", "The Marvelous Land of Oz"));
        assertFalse(Matching.titlesMatch("Oz", "The Wonderful Wizard of Oz"));
        assertFalse(Matching.titlesMatch("Peter Pan", "Peter and Wendy"));
    }

    @Test
    void authorMatchesInEitherNameOrder() {
        assertTrue(Matching.authorMatches(List.of("L. Frank Baum"), "L. Frank Baum"));
        assertTrue(Matching.authorMatches(List.of("L. Frank Baum"), "Baum, L. Frank (Lyman Frank)"));
        assertFalse(Matching.authorMatches(List.of("L. Frank Baum"), "Ruth Plumly Thompson"));
        assertTrue(Matching.authorMatches(List.of(), "Anyone"));
    }
}
