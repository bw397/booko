package com.github.bw397.booko.download;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Decides whether a source's record is the book the user asked for. */
public final class Matching {

    private static final Set<String> STOP_WORDS = Set.of("the", "a", "an", "and", "of");

    private Matching() {
    }

    /** The main title: before any subtitle (":"), combined-volume ("/") or series ("(...)") part. */
    public static String mainTitle(String title) {
        String t = title.split("[:/(;]")[0].strip();
        return t.isEmpty() ? title.strip() : t;
    }

    /** True when the significant words of the shorter title all appear in the longer one, in order. */
    public static boolean titlesMatch(String wanted, String found) {
        List<String> a = words(mainTitle(wanted));
        List<String> b = words(mainTitle(found));
        if (a.isEmpty() || b.isEmpty()) return false;
        List<String> shorter = a.size() <= b.size() ? a : b;
        List<String> longer = shorter == a ? b : a;
        // Avoid "Oz" matching every Oz book: the shorter title must cover most of the longer one.
        if (shorter.size() * 2 < longer.size()) return false;
        int i = 0;
        for (String w : longer) {
            if (i < shorter.size() && w.equals(shorter.get(i))) i++;
        }
        return i == shorter.size();
    }

    /** True when any wanted author's surname appears in the found author text (either name order). */
    public static boolean authorMatches(Collection<String> wantedAuthors, String foundAuthor) {
        if (wantedAuthors.isEmpty()) return true;
        Set<String> found = Set.copyOf(tokens(foundAuthor));
        return wantedAuthors.stream().map(Matching::surname).anyMatch(found::contains);
    }

    /** Lower-case surname of a "First Last" name. */
    public static String surname(String name) {
        List<String> t = tokens(name);
        return t.isEmpty() ? "" : t.getLast();
    }

    private static List<String> words(String title) {
        // Crude plural folding, so "Adventure" matches "Adventures" and "Alices" matches "Alice's".
        return tokens(title).stream().filter(w -> !STOP_WORDS.contains(w))
                .map(w -> w.length() > 3 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w)
                .toList();
    }

    private static List<String> tokens(String s) {
        String folded = s.toLowerCase(Locale.ROOT).replace("'s", "").replace("’s", "");
        return Arrays.stream(folded.split("[^\\p{L}\\p{N}]+")).filter(w -> !w.isEmpty())
                .collect(Collectors.toList());
    }
}
