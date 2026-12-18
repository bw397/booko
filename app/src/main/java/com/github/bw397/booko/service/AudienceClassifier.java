package com.github.bw397.booko.service;

import com.github.bw397.booko.model.Audience;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Infers a book's audience and content flags from its subject tags. */
public final class AudienceClassifier {

    private static final Pattern GRADE = Pattern.compile("reading level-grade (\\d+)");
    private static final List<String> CHILDREN_MARKERS = List.of(
            "picture book", "board book", "stories in rhyme", "early reader", "beginning reader",
            "reading level-kindergarten", "reading level-preschool", "easy reader", "bedtime");
    private static final List<String> YA_MARKERS = List.of("young adult", "teen");
    private static final List<String> MIDDLE_GRADE_MARKERS = List.of("juvenile", "children's", "middle grade");
    private static final List<String> MATURE_MARKERS = List.of(
            "erotic", "erotica", "bdsm", "sexual", "pornograph", "explicit");

    private AudienceClassifier() {
    }

    /** The audiences a book appears to be written for; {@code ADULT} when nothing says otherwise. */
    public static Set<Audience> classify(Collection<String> subjects) {
        Set<Audience> result = EnumSet.noneOf(Audience.class);
        for (String raw : subjects) {
            String s = raw.toLowerCase(Locale.ROOT);
            Matcher grade = GRADE.matcher(s);
            if (grade.find()) {
                int g = Integer.parseInt(grade.group(1));
                result.add(g <= 3 ? Audience.CHILDREN : g <= 7 ? Audience.MIDDLE_GRADE : Audience.YOUNG_ADULT);
            } else if (containsAny(s, CHILDREN_MARKERS)) {
                result.add(Audience.CHILDREN);
            } else if (containsAny(s, YA_MARKERS)) {
                result.add(Audience.YOUNG_ADULT);
            } else if (containsAny(s, MIDDLE_GRADE_MARKERS)) {
                result.add(Audience.MIDDLE_GRADE);
            }
        }
        if (result.isEmpty()) {
            result.add(Audience.ADULT);
        }
        return result;
    }

    /** Whether the subjects mark the book as explicit / adults-only. */
    public static boolean isMature(Collection<String> subjects) {
        return subjects.stream().map(s -> s.toLowerCase(Locale.ROOT)).anyMatch(s -> containsAny(s, MATURE_MARKERS));
    }

    private static boolean containsAny(String s, List<String> needles) {
        return needles.stream().anyMatch(s::contains);
    }
}
