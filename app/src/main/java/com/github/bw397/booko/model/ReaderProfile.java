package com.github.bw397.booko.model;

import java.util.List;

/**
 * Who the books are for.
 *
 * @param age        reader's age in years
 * @param gender     reader's gender
 * @param favourites titles of books or series the reader enjoys (free text, e.g. "Harry Potter")
 */
public record ReaderProfile(int age, Gender gender, List<String> favourites) {

    public static final int FAVOURITE_COUNT = 3;

    public ReaderProfile {
        if (age < 1 || age > 120) {
            throw new IllegalArgumentException("age must be between 1 and 120");
        }
        gender = gender == null ? Gender.UNSPECIFIED : gender;
        favourites = favourites.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
