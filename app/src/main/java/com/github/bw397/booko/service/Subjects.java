package com.github.bw397.booko.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.IntStream;

/** Cleans up subject tags: drops bookkeeping noise and picks the ones worth searching on. */
final class Subjects {

    private static final Set<String> GENERIC = Set.of(
            "fiction", "general", "classics", "classic", "literature", "novel", "novels", "juvenile fiction",
            "children's fiction", "children's stories", "children's literature", "young adult fiction",
            "juvenile literature", "juvenile works", "child and youth fiction", "fiction, general",
            "english literature", "american literature", "fiction in english", "english fiction",
            "american fiction", "juvenile", "young adult", "teen", "fiction & literature", "books and reading");
    private static final List<String> NOISE = List.of(
            "reading level", "translation", "staff pick", "nyt:", "new york times", "bestseller", "large type",
            "accessible book", "protected daisy", "in library", "lending library", "award", "open_syllabus",
            "specimens", "tie-in", "pictorial", "toy and movable", "(", "comic books, strips", "textbook",
            "study guide", "criticism", "interpretation", "readers", "language", ", general", "fiction, ",
            "motion pictures", "romans", "nouvelles", "novela", "roman", "literature and fiction",
            "children's books", "juvenile fantasy", "juvenile fiction", "graphic novels");
    /** Subjects containing these are good, broad "find me more like this" searches. */
    private static final List<String> GENRE_WORDS = List.of(
            "fantasy", "magic", "adventure", "mystery", "detective", "science fiction", "dystopia", "horror",
            "ghost", "humor", "humorous", "funny", "school", "friendship", "family", "animals", "romance",
            "historical", "war", "space", "dragons", "wizards", "witches", "quest", "survival", "thriller",
            "supernatural", "mythology", "superheroes", "spies", "pirates", "time travel", "robots", "sports");

    private Subjects() {
    }

    /** Lower-cased, without Library-of-Congress style ", fiction" / ", juvenile fiction" suffixes. */
    static String normalize(String subject) {
        return subject.strip().toLowerCase(Locale.ROOT)
                .replaceFirst(",\\s*(juvenile\\s+)?(fiction|literature)$", "");
    }

    static boolean isUseful(String subject) {
        String s = normalize(subject);
        if (s.isEmpty() || s.length() > 40 || GENERIC.contains(s)) return false;
        if (s.matches("(juvenile|young adult|children's) .*")) return false;
        if (!s.chars().allMatch(c -> c < 128)) return false; // mostly non-English duplicates
        return NOISE.stream().noneMatch(s::contains);
    }

    /** Normalized, de-duplicated, useful subjects in their original order. */
    static Set<String> useful(Collection<String> subjects) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : subjects) {
            if (isUseful(s)) out.add(normalize(s));
        }
        return out;
    }

    /** The {@code n} subjects most worth searching on, favouring recognisable genres and early (common) tags. */
    static List<String> searchable(Collection<String> subjects, int n) {
        List<String> list = List.copyOf(useful(subjects));
        Comparator<Integer> byValue = Comparator.comparingDouble(i -> -searchValue(list.get(i), i));
        return IntStream.range(0, list.size()).boxed().sorted(byValue).limit(n).map(list::get).toList();
    }

    private static double searchValue(String subject, int position) {
        double v = -position * 0.1;
        if (GENRE_WORDS.stream().anyMatch(subject::contains)) v += 5;
        if (subject.endsWith("fiction")) v += 1;
        return v;
    }
}
