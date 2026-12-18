package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.source.Http;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * <a href="https://www.gutenberg.org">Project Gutenberg</a>, via its official OPDS catalog feeds: the same feeds
 * e-reader apps use. Requests are made one at a time with a pause between them, as Gutenberg asks of programs.
 */
public final class GutenbergSource implements DownloadSource {

    static final String BASE = "https://www.gutenberg.org";
    private static final String ATOM = "http://www.w3.org/2005/Atom";
    private static final String ACQUISITION = "http://opds-spec.org/acquisition";
    private static final Pattern EBOOK_ID = Pattern.compile("/ebooks/(\\d+)\\.opds$");
    private static final long PAUSE_MILLIS = 1000;

    private final Http http = new Http();
    private final Object throttle = new Object();
    private long lastRequest;

    @Override
    public String id() {
        return "gutenberg";
    }

    @Override
    public String name() {
        return "Project Gutenberg";
    }

    @Override
    public String description() {
        return "70,000+ free public-domain ebooks, mostly classics published before 1930";
    }

    /** One result of a catalog search. */
    record SearchHit(String ebookId, String title, String author) {
    }

    @Override
    public List<DownloadCandidate> find(BookInfo book) throws IOException, InterruptedException {
        String author = book.authors().isEmpty() ? "" : " " + Matching.surname(book.authors().getFirst());
        String query = Matching.mainTitle(book.title()) + author;
        Document results = fetch(BASE + "/ebooks/search.opds/?query=" + Http.encode(query));
        Optional<SearchHit> hit = parseSearch(results).stream()
                .filter(h -> Matching.titlesMatch(book.title(), h.title()))
                .filter(h -> Matching.authorMatches(book.authors(), h.author()))
                .findFirst();
        if (hit.isEmpty()) return List.of();
        Document entry = fetch(BASE + "/ebooks/" + hit.get().ebookId() + ".opds");
        return parseFiles(entry, book, hit.get());
    }

    static List<SearchHit> parseSearch(Document feed) {
        List<SearchHit> hits = new ArrayList<>();
        for (Element entry : children(feed.getDocumentElement(), "entry")) {
            Matcher id = EBOOK_ID.matcher(text(entry, "id"));
            if (!id.find()) continue; // navigation entries such as "Sort by popularity"
            hits.add(new SearchHit(id.group(1), text(entry, "title"), text(entry, "content")));
        }
        return hits;
    }

    static List<DownloadCandidate> parseFiles(Document feed, BookInfo requested, SearchHit hit) {
        List<DownloadCandidate> files = new ArrayList<>();
        String page = BASE + "/ebooks/" + hit.ebookId();
        for (Element entry : children(feed.getDocumentElement(), "entry")) {
            for (Element link : children(entry, "link")) {
                if (!ACQUISITION.equals(link.getAttribute("rel"))) continue;
                String href = link.getAttribute("href");
                Format format = formatOf(link.getAttribute("type"), href);
                if (format == null) continue;
                long size = parseLong(link.getAttribute("length"));
                files.add(new DownloadCandidate(requested, "Project Gutenberg", hit.title(), hit.author(), format,
                        link.getAttribute("title"), quality(href), size, URI.create(href), extension(format, href),
                        page));
            }
        }
        return files;
    }

    private static Format formatOf(String mimeType, String href) {
        return switch (mimeType) {
            case "application/epub+zip" -> Format.EPUB;
            case "application/x-mobipocket-ebook" -> Format.KINDLE;
            case "application/pdf" -> Format.PDF;
            default -> mimeType.startsWith("text/plain") || href.contains(".txt") ? Format.TEXT : null;
        };
    }

    /** Newer formats and editions with illustrations first. */
    private static int quality(String href) {
        int q = href.contains("noimages") ? 0 : 2;
        if (href.contains("epub3") || href.contains("kf8")) q++;
        return q;
    }

    private static String extension(Format format, String href) {
        return switch (format) {
            case EPUB -> "epub";
            case KINDLE -> href.contains("kf8") ? "azw3" : "mobi";
            case PDF -> "pdf";
            case TEXT -> "txt";
        };
    }

    private Document fetch(String url) throws IOException, InterruptedException {
        synchronized (throttle) {
            long wait = lastRequest + PAUSE_MILLIS - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(wait);
            try {
                return parseXml(http.getBytes(url, "application/atom+xml"));
            } finally {
                lastRequest = System.currentTimeMillis();
            }
        }
    }

    static Document parseXml(byte[] xml) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Unreadable catalog response", e);
        }
    }

    /** Direct Atom children of {@code parent} with this local name. */
    private static List<Element> children(Element parent, String name) {
        List<Element> out = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element e && ATOM.equals(e.getNamespaceURI()) && name.equals(e.getLocalName())) {
                out.add(e);
            }
        }
        return out;
    }

    private static String text(Element parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? "" : found.getFirst().getTextContent().strip();
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
