package com.github.bw397.booko.model;

import java.util.EnumSet;
import java.util.Set;

/** The intended readership of a book, coarsely bucketed. */
public enum Audience {
    CHILDREN("Children"),
    MIDDLE_GRADE("Middle grade"),
    YOUNG_ADULT("Young adult"),
    ADULT("Adult");

    private final String label;

    Audience(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }

    /** The audience a reader of this age most naturally belongs to. */
    public static Audience forAge(int age) {
        if (age <= 7) return CHILDREN;
        if (age <= 11) return MIDDLE_GRADE;
        if (age <= 17) return YOUNG_ADULT;
        return ADULT;
    }

    /** Audiences whose books are appropriate for a reader of this age. */
    public static Set<Audience> suitableForAge(int age) {
        if (age <= 7) return EnumSet.of(CHILDREN);
        if (age <= 11) return EnumSet.of(CHILDREN, MIDDLE_GRADE);
        if (age <= 15) return EnumSet.of(MIDDLE_GRADE, YOUNG_ADULT);
        if (age <= 17) return EnumSet.of(YOUNG_ADULT, ADULT);
        return EnumSet.of(YOUNG_ADULT, ADULT);
    }
}
