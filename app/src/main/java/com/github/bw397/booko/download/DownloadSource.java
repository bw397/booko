package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;

import java.io.IOException;
import java.util.List;

/** A site books can be legally downloaded from. Implementations must be thread-safe. */
public interface DownloadSource {

    /** Stable id, used to remember whether the user turned this source off. */
    String id();

    /** Display name, e.g. "Project Gutenberg". */
    String name();

    /** One line telling the user what this source has. */
    String description();

    /** Files this source has for the book; empty when it doesn't have it. */
    List<DownloadCandidate> find(BookInfo book) throws IOException, InterruptedException;
}
