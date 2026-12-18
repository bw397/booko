package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;

import java.net.URI;

/**
 * One downloadable file a source offers for a requested book.
 *
 * @param requested   the book the user asked for
 * @param source      display name of the source
 * @param title       title as the source has it
 * @param author      author as the source has it
 * @param format      file format
 * @param variant     the source's description of this file, e.g. "EPUB3 (E-readers incl. Send-to-Kindle)"
 * @param quality     ranks files of the same format from one source: higher is better (e.g. with images)
 * @param sizeBytes   file size, or -1 if unknown
 * @param url         where to download it
 * @param extension   file extension to save it with, without the dot
 * @param pageUrl     the source's page for the book, or null
 */
public record DownloadCandidate(
        BookInfo requested,
        String source,
        String title,
        String author,
        Format format,
        String variant,
        int quality,
        long sizeBytes,
        URI url,
        String extension,
        String pageUrl) {
}
