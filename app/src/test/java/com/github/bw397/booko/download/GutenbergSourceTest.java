package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Parses real Gutenberg OPDS responses saved under src/test/resources/gutenberg. */
class GutenbergSourceTest {

    private static Document fixture(String name) throws IOException {
        try (InputStream in = GutenbergSourceTest.class.getResourceAsStream("/gutenberg/" + name)) {
            return GutenbergSource.parseXml(in.readAllBytes());
        }
    }

    private final BookInfo oz = new BookInfo("Open Library", "/works/OL1W", "The Wonderful Wizard of Oz",
            List.of("L. Frank Baum"), 1900, List.of(), null, 0, 0, null, true);

    @Test
    void parsesSearchHitsSkippingNavigationEntries() throws IOException {
        List<GutenbergSource.SearchHit> hits = GutenbergSource.parseSearch(fixture("search-oz.xml"));

        assertFalse(hits.isEmpty());
        assertEquals(new GutenbergSource.SearchHit("55", "The Wonderful Wizard of Oz", "L. Frank Baum"),
                hits.getFirst());
        assertTrue(hits.stream().allMatch(h -> h.ebookId().matches("\\d+")));
    }

    @Test
    void parsesEveryDownloadableFile() throws IOException {
        var hit = new GutenbergSource.SearchHit("55", "The Wonderful Wizard of Oz", "L. Frank Baum");
        List<DownloadCandidate> files = GutenbergSource.parseFiles(fixture("ebook-55.xml"), oz, hit);

        assertEquals(6, files.size());
        DownloadCandidate epub3 = files.stream()
                .filter(f -> f.url().toString().endsWith("55.epub3.images")).findFirst().orElseThrow();
        assertEquals(Format.EPUB, epub3.format());
        assertEquals("epub", epub3.extension());
        assertTrue(epub3.sizeBytes() > 100_000);
        assertEquals("https://www.gutenberg.org/ebooks/55", epub3.pageUrl());
        assertSame(oz, epub3.requested());

        DownloadCandidate kf8 = files.stream()
                .filter(f -> f.url().toString().endsWith(".kf8.images")).findFirst().orElseThrow();
        assertEquals(Format.KINDLE, kf8.format());
        assertEquals("azw3", kf8.extension());

        DownloadCandidate noImages = files.stream()
                .filter(f -> f.url().toString().endsWith(".epub.noimages")).findFirst().orElseThrow();
        assertTrue(epub3.quality() > noImages.quality());
    }

    @Test
    void bestFirstPrefersChosenFormatThenQuality() throws IOException {
        var hit = new GutenbergSource.SearchHit("55", "The Wonderful Wizard of Oz", "L. Frank Baum");
        List<DownloadCandidate> files = new java.util.ArrayList<>(
                GutenbergSource.parseFiles(fixture("ebook-55.xml"), oz, hit));

        files.sort(new DownloadFinder(List.of(), Format.EPUB).bestFirst());
        assertTrue(files.getFirst().url().toString().endsWith(".epub3.images"));

        files.sort(new DownloadFinder(List.of(), Format.KINDLE).bestFirst());
        assertTrue(files.getFirst().url().toString().endsWith(".kf8.images"));
    }
}
