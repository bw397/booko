package com.github.bw397.booko.model;

import java.util.Set;

/**
 * A suggested book for the reader.
 *
 * @param book      the book
 * @param audiences who the book is written for
 * @param reason    short human-readable explanation of why it was suggested
 * @param score     ranking score (higher is better)
 */
public record Recommendation(BookInfo book, Set<Audience> audiences, String reason, double score) {
}
