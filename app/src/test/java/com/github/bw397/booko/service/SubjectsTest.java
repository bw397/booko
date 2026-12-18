package com.github.bw397.booko.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SubjectsTest {

    @Test
    void dropsNoise() {
        assertEquals(List.of("fantasy", "dwarves"), List.copyOf(Subjects.useful(List.of(
                "Fantasy", "Fiction", "Juvenile fiction", "Reading Level-Grade 11", "Ficción fantástica",
                "Middle Earth (Imaginary place)", "Open Library Staff Picks", "Dwarves", "fantasy"))));
    }

    @Test
    void prefersGenresForSearching() {
        List<String> picked = Subjects.searchable(List.of(
                "Arkenstone", "Thrushes", "Fantasy", "Dragons in fiction", "Trolls", "Quests (Expeditions)"), 2);
        assertEquals(java.util.Set.of("fantasy", "dragons in fiction"), java.util.Set.copyOf(picked));
    }
}
