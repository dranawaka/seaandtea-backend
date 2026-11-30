package com.seaandtea.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

/**
 * Keeps article HTML limited to the tags the editor produces.
 * Script, style, and event-handler attributes are removed.
 */
public final class ArticleHtmlSanitizer {

    static final int MAX_IMAGES = 20;

    private static final Safelist SAFELIST = Safelist.none()
            .addTags("p", "br", "div", "span", "strong", "b", "em", "i", "u",
                    "h2", "h3", "h4", "ul", "ol", "li", "a", "img", "blockquote")
            .addAttributes("a", "href", "target", "rel")
            .addAttributes("img", "src", "alt")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https");

    private ArticleHtmlSanitizer() {
    }

    public static String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String cleaned = Jsoup.clean(html, SAFELIST);
        Document doc = Jsoup.parseBodyFragment(cleaned);
        for (Element link : doc.select("a")) {
            String href = link.attr("href");
            if (!isSafeHref(href)) {
                link.unwrap();
                continue;
            }
            link.attr("rel", "noopener noreferrer");
            link.attr("target", "_blank");
        }
        for (Element image : doc.select("img")) {
            String src = image.attr("src");
            if (!isHttpUrl(src)) {
                image.remove();
                continue;
            }
            String alt = image.attr("alt");
            if (alt.length() > 200) {
                image.attr("alt", alt.substring(0, 200));
            }
        }
        return doc.body().html().trim();
    }

    public static String toPlainText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parse(html).text().replaceAll("\\s+", " ").trim();
    }

    public static String firstImageSrc(String html) {
        if (html == null || html.isBlank()) {
            return null;
        }
        Element image = Jsoup.parse(html).selectFirst("img[src]");
        if (image == null) {
            return null;
        }
        String src = image.attr("src");
        return isHttpUrl(src) ? src : null;
    }

    public static int imageCount(String html) {
        if (html == null || html.isBlank()) {
            return 0;
        }
        return Jsoup.parse(html).select("img[src]").size();
    }

    public static boolean hasContent(String html) {
        if (html == null || html.isBlank()) {
            return false;
        }
        return !toPlainText(html).isBlank() || imageCount(html) > 0;
    }

    private static boolean isSafeHref(String href) {
        if (href == null) {
            return false;
        }
        String value = href.trim().toLowerCase();
        return value.startsWith("http://") || value.startsWith("https://") || value.startsWith("mailto:");
    }

    private static boolean isHttpUrl(String url) {
        if (url == null) {
            return false;
        }
        String value = url.trim().toLowerCase();
        return value.startsWith("http://") || value.startsWith("https://");
    }
}
