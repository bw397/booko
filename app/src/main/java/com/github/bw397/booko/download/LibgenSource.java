package com.github.bw397.booko.download;

import com.github.bw397.booko.model.BookInfo;
import com.github.bw397.booko.source.Http;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * <a href="https://libgen.bz">Library Genesis</a> (libgen.bz / libgen.li family). Searches the HTML catalog
 * at {@code /index.php?req=…}, picks a title/author match, then follows the first mirror link
 * ({@code /ads.php?md5=…}) to a short-lived {@code get.php} download URL — the same path e-reader tools use.
 * Requests are throttled with a short pause between them.
 */
public final class LibgenSource implements DownloadSource {

    /** Catalog / ads hosts that share the same HTML layout (libgen.li family). Tried in order. */
    static final String[] MIRRORS = {
            "https://libgen.bz",
            "https://libgen.li",
            "https://libgen.la",
            "https://libgen.gl",
            "https://libgen.vg",
    };
    static final String BASE = MIRRORS[0];
    private static final long PAUSE_MILLIS = 1000;

    /** One data row from the search results table. */
    record SearchHit(
            String md5,
            String title,
            String author,
            String extension,
            String sizeText,
            String mirrorsHtml) {
    }

    private final Http http = new Http();
    private final Object throttle = new Object();
    private long lastRequest;

    @Override
    public String id() {
        return "libgen";
    }

    @Override
    public String name() {
        return "Library Genesis";
    }

    @Override
    public String description() {
        return "Large shadow library of ebooks (fiction, non-fiction, comics, standards); many mirrors";
    }

    @Override
    public List<DownloadCandidate> find(BookInfo book) throws IOException, InterruptedException {
        String author = book.authors().isEmpty() ? "" : " " + Matching.surname(book.authors().getFirst());
        String query = Matching.mainTitle(book.title()) + author;
        log("searching \"" + query + "\"");
        String html = searchCatalog(query);
        List<SearchHit> hits = parseSearch(html);
        log(hits.size() + " catalog row" + (hits.size() == 1 ? "" : "s"));

        List<SearchHit> matches = hits.stream()
                .filter(h -> Matching.titlesMatch(book.title(), h.title()))
                .filter(h -> Matching.authorMatches(book.authors(), h.author()))
                .toList();
        if (matches.isEmpty()) {
            matches = hits.stream()
                    .filter(h -> Matching.titlesMatch(book.title(), h.title()))
                    .toList();
            if (!matches.isEmpty()) log("no author match; trying " + matches.size() + " title-only row(s)");
        }
        if (matches.isEmpty()) {
            log("no match for \"" + book.title() + "\"");
            return List.of();
        }

        // Prefer earlier rows; on 500 / missing get.php / unsupported format, try the next match.
        for (int i = 0; i < matches.size(); i++) {
            SearchHit hit = matches.get(i);
            log("trying match " + (i + 1) + "/" + matches.size() + ": \"" + hit.title() + "\" [" + hit.extension() + "]");
            try {
                List<DownloadCandidate> files = resolveFiles(book, hit);
                if (!files.isEmpty()) return files;
                log("no usable link; trying next result");
            } catch (IOException e) {
                log("failed (" + e.getMessage() + "); trying next result");
            }
        }
        log("all " + matches.size() + " matching result(s) failed");
        return List.of();
    }

    /** GET /index.php on each catalog host until one returns a parseable results page. */
    private String searchCatalog(String query) throws IOException, InterruptedException {
        String path = "/index.php?req=" + Http.encode(query) + "&res=25";
        IOException lastError = null;
        for (String host : MIRRORS) {
            try {
                log("catalog " + host);
                String html = fetch(host + path);
                if (html.contains("tablelibgen") || html.contains("ads.php?md5=")) {
                    return html;
                }
                log("unexpected page from " + host + "; trying next catalog mirror");
            } catch (IOException e) {
                lastError = e;
                log("catalog " + host + " failed (" + e.getMessage() + "); trying next");
            }
        }
        if (lastError != null) throw lastError;
        throw new IOException("No libgen catalog mirror answered");
    }

    /**
     * Parse {@code #tablelibgen} body rows. Columns (libgen.li family):
     * Title/Series | Author(s) | Publisher | Year | Language | Pages | Size | Ext. | Mirrors
     */
    static List<SearchHit> parseSearch(String html) {
        List<SearchHit> hits = new ArrayList<>();
        // Each result row contains at least one ads.php?md5= link
        Pattern row = Pattern.compile(
                "<tr[^>]*>\\s*<td>(.*?)</td>\\s*<td>(.*?)</td>\\s*<td>.*?</td>\\s*<td>.*?</td>"
                        + "\\s*<td>.*?</td>\\s*<td>.*?</td>\\s*<td>(.*?)</td>\\s*<td>(.*?)</td>\\s*<td>(.*?)</td>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher m = row.matcher(html);
        while (m.find()) {
            String titleCell = m.group(1);
            String authorCell = m.group(2);
            String sizeCell = m.group(3);
            String extCell = m.group(4);
            String mirrorsCell = m.group(5);

            Matcher md5m = Pattern.compile("md5=([a-fA-F0-9]{32})", Pattern.CASE_INSENSITIVE)
                    .matcher(mirrorsCell);
            if (!md5m.find()) continue;

            String title = plainText(titleCell);
            // Prefer the bold primary title when present
            Matcher bold = Pattern.compile("<b>(.*?)</b>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                    .matcher(titleCell);
            if (bold.find()) {
                String b = plainText(bold.group(1));
                if (!b.isBlank()) title = b;
            }
            String author = plainText(authorCell);
            String extension = plainText(extCell).toLowerCase(Locale.ROOT);
            String sizeText = plainText(sizeCell);

            if (title.isBlank() || extension.isBlank()) continue;
            SearchHit hit = new SearchHit(md5m.group(1).toLowerCase(Locale.ROOT), title, author, extension,
                    sizeText, mirrorsCell);
            hits.add(hit);
            log("  " + hits.size() + ". " + hit.title() + " — " + hit.author()
                    + " [" + hit.extension() + (hit.sizeText().isBlank() ? "" : ", " + hit.sizeText()) + "]");
        }
        return hits;
    }

    /**
     * Resolve one catalog row to a download candidate. Returns empty on soft failures
     * (unsupported format, no get.php). Throws {@link IOException} on hard HTTP errors
     * (e.g. 500) so the caller can move on to the next result.
     */
    private List<DownloadCandidate> resolveFiles(BookInfo requested, SearchHit hit)
            throws IOException, InterruptedException {
        Format format = formatOf(hit.extension());
        if (format == null) {
            log("skipping unsupported format " + hit.extension() + " for \"" + hit.title() + "\"");
            return List.of();
        }

        // ads.php / catalog hosts first, then external mirrors from the row (libgen.me, .pw, …).
        List<String> mirrorPages = mirrorPages(hit);
        IOException lastError = null;
        for (int i = 0; i < mirrorPages.size(); i++) {
            String pageUrl = mirrorPages.get(i);
            log("resolving mirror " + (i + 1) + "/" + mirrorPages.size() + " " + hostLabel(pageUrl)
                    + " for \"" + hit.title() + "\" (" + hit.md5() + ")");
            try {
                String pageHtml = fetch(pageUrl);
                String download = extractDownloadUrl(pageHtml);
                if (download == null) {
                    log("no download link on " + hostLabel(pageUrl) + "; trying next mirror");
                    continue;
                }
                String origin = originOf(pageUrl);
                download = absoluteUrl(download, origin);

                long size = parseSizeBytes(hit.sizeText());
                log("ready via " + hostLabel(pageUrl) + " "
                        + extension(format, hit.extension()) + " " + hit.sizeText() + " " + download);
                return List.of(new DownloadCandidate(
                        requested,
                        "Library Genesis",
                        hit.title(),
                        hit.author(),
                        format,
                        hit.extension(),
                        quality(hit.extension()),
                        size,
                        URI.create(download),
                        extension(format, hit.extension()),
                        pageUrl));
            } catch (IOException e) {
                lastError = e;
                log("mirror " + hostLabel(pageUrl) + " error (" + e.getMessage() + "); trying next");
            }
        }
        if (lastError != null) throw lastError;
        log("no download link on any mirror for \"" + hit.title() + "\"");
        return List.of();
    }

    /**
     * Landing pages to try for one file, in order:
     * <ol>
     *   <li>{@code ads.php?md5=} on each catalog host (and any ads.php links from the row)</li>
     *   <li>External mirrors listed on the row (libgen.me, libgen.pw, randombook, …)</li>
     * </ol>
     */
    static List<String> mirrorPages(SearchHit hit) {
        List<String> ads = new ArrayList<>();
        List<String> external = new ArrayList<>();

        Matcher m = Pattern.compile(
                "href=[\"']([^\"']+)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(hit.mirrorsHtml());
        while (m.find()) {
            String href = m.group(1).replace("&amp;", "&").strip();
            if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:")) continue;
            String lower = href.toLowerCase(Locale.ROOT);
            if (lower.contains("ads.php") && lower.contains("md5=")) {
                if (href.startsWith("http://") || href.startsWith("https://")) {
                    addUnique(ads, href);
                } else {
                    String path = href.startsWith("/") ? href : "/" + href;
                    for (String host : MIRRORS) {
                        addUnique(ads, host + path);
                    }
                }
            } else if (looksLikeExternalMirror(href, hit.md5())) {
                if (href.startsWith("http://") || href.startsWith("https://")) {
                    addUnique(external, href);
                }
            }
        }

        for (String host : MIRRORS) {
            addUnique(ads, host + "/ads.php?md5=" + hit.md5());
        }
        // Known external SPA mirrors when the row omitted them
        for (String template : EXTERNAL_MIRROR_TEMPLATES) {
            addUnique(external, template.replace("{md5}", hit.md5()));
        }

        List<String> urls = new ArrayList<>(ads.size() + external.size());
        urls.addAll(ads);
        urls.addAll(external);
        return urls;
    }

    /** Book pages on third-party mirrors that often appear in the Mirrors column. */
    private static final String[] EXTERNAL_MIRROR_TEMPLATES = {
            "https://libgen.me/book/{md5}",
            "https://libgen.pw/book/{md5}",
            "https://randombook.org/book/{md5}",
    };

    private static boolean looksLikeExternalMirror(String href, String md5) {
        String lower = href.toLowerCase(Locale.ROOT);
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))) return false;
        // Skip catalog hosts already covered via ads.php
        for (String host : MIRRORS) {
            if (lower.startsWith(host.toLowerCase(Locale.ROOT))) return false;
        }
        // Prefer links that reference this file (md5) or known mirror path shapes
        return lower.contains(md5.toLowerCase(Locale.ROOT))
                || lower.contains("/book/")
                || lower.contains("/md5/")
                || lower.contains("libgen.me")
                || lower.contains("libgen.pw")
                || lower.contains("randombook");
    }

    private static String hostLabel(String url) {
        try {
            String host = URI.create(url).getHost();
            return host != null ? host : url;
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    private static void addUnique(List<String> urls, String url) {
        if (!urls.contains(url)) urls.add(url);
    }

    /** Scheme + host (+ port) of a URL, or {@link #BASE} if unparseable. */
    private static String originOf(String url) {
        try {
            URI u = URI.create(url);
            if (u.getScheme() != null && u.getHost() != null) {
                String origin = u.getScheme() + "://" + u.getHost();
                if (u.getPort() > 0) origin += ":" + u.getPort();
                return origin;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return BASE;
    }

    private static String absoluteUrl(String href, String origin) {
        if (href.startsWith("http://") || href.startsWith("https://")) return href;
        if (href.startsWith("/")) return origin + href;
        return origin + "/" + href;
    }

    /**
     * Pull a direct download URL from a mirror landing page.
     * Prefers classic {@code get.php?md5=…&key=…}, then other common download hrefs.
     */
    private static String extractDownloadUrl(String html) {
        if (html == null || html.isBlank()) return null;
        Matcher getPhp = Pattern.compile(
                "href=[\"']([^\"']*get\\.php\\?md5=[a-fA-F0-9]{32}[^\"']*)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(html);
        if (getPhp.find()) return getPhp.group(1).replace("&amp;", "&");

        // library.lol-style / Cloudflare / generic "GET" / "Download" anchors
        Matcher labeled = Pattern.compile(
                "href=[\"']([^\"']+)[\"'][^>]*>\\s*(?:<[^>]+>\\s*)*(?:GET|Download|CLOUDFLARE|IPFS)\\b",
                Pattern.CASE_INSENSITIVE).matcher(html);
        while (labeled.find()) {
            String href = labeled.group(1).replace("&amp;", "&");
            if (isPlausibleDownloadHref(href)) return href;
        }

        Matcher any = Pattern.compile(
                "href=[\"']([^\"']*(?:get\\.php|/get/|/download/|download\\.php)[^\"']*)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(html);
        while (any.find()) {
            String href = any.group(1).replace("&amp;", "&");
            if (isPlausibleDownloadHref(href)) return href;
        }
        return null;
    }

    private static boolean isPlausibleDownloadHref(String href) {
        if (href == null || href.isBlank()) return false;
        String lower = href.toLowerCase(Locale.ROOT);
        if (lower.startsWith("#") || lower.startsWith("javascript:")) return false;
        if (lower.contains("ads.php")) return false;
        return lower.contains("get.php")
                || lower.contains("/get/")
                || lower.contains("download")
                || lower.contains("cloudflare")
                || lower.contains("ipfs");
    }

    private static Format formatOf(String extension) {
        return switch (extension.toLowerCase(Locale.ROOT)) {
            case "epub" -> Format.EPUB;
            case "mobi", "azw", "azw3", "prc" -> Format.KINDLE;
            case "pdf" -> Format.PDF;
            case "txt", "fb2", "rtf", "doc", "docx" -> Format.TEXT;
            default -> null;
        };
    }

    /** Prefer EPUB, then Kindle formats, then PDF/text. */
    private static int quality(String extension) {
        return switch (extension.toLowerCase(Locale.ROOT)) {
            case "epub" -> 3;
            case "azw3", "kf8" -> 2;
            case "mobi", "azw" -> 1;
            case "pdf" -> 0;
            default -> -1;
        };
    }

    private static String extension(Format format, String rawExt) {
        return switch (format) {
            case EPUB -> "epub";
            case KINDLE -> rawExt.equalsIgnoreCase("azw3") || rawExt.equalsIgnoreCase("kf8") ? "azw3" : "mobi";
            case PDF -> "pdf";
            case TEXT -> rawExt.isBlank() ? "txt" : rawExt.toLowerCase(Locale.ROOT);
        };
    }

    /** Parse sizes like {@code 1 MB}, {@code 586 kB}, {@code 2.3 GB}. */
    static long parseSizeBytes(String sizeText) {
        if (sizeText == null || sizeText.isBlank()) return -1;
        Matcher m = Pattern.compile(
                "([0-9]+(?:\\.[0-9]+)?)\\s*(B|KB|MB|GB|TB|kB|KiB|MiB|GiB)?",
                Pattern.CASE_INSENSITIVE).matcher(sizeText.replace('\u00a0', ' ').trim());
        if (!m.find()) return -1;
        double n = Double.parseDouble(m.group(1));
        String unit = m.group(2) == null ? "B" : m.group(2).toUpperCase(Locale.ROOT);
        double mult = switch (unit) {
            case "KB", "KIB" -> 1024d;
            case "MB", "MIB" -> 1024d * 1024;
            case "GB", "GIB" -> 1024d * 1024 * 1024;
            case "TB" -> 1024d * 1024 * 1024 * 1024;
            default -> 1d;
        };
        return (long) (n * mult);
    }

    private String fetch(String url) throws IOException, InterruptedException {
        synchronized (throttle) {
            long wait = lastRequest + PAUSE_MILLIS - System.currentTimeMillis();
            if (wait > 0) {
                log("waiting " + wait + "ms");
                Thread.sleep(wait);
            }
            log("GET " + url);
            try {
                byte[] bytes = http.getBytes(url, "text/html");
                log("  " + bytes.length + " bytes");
                return new String(bytes, StandardCharsets.UTF_8);
            } finally {
                lastRequest = System.currentTimeMillis();
            }
        }
    }

    private static void log(String message) {
        System.out.println("[libgen] " + message);
        System.out.flush();
    }

    /** Strip tags and collapse whitespace. */
    private static String plainText(String html) {
        if (html == null) return "";
        String t = html
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?i)<br\\s*/?>", " ")
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
        return t.replaceAll("\\s+", " ").strip();
    }
}
