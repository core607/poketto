package io.github.core607.poketto.content;

import java.time.Instant;
import java.util.List;

/**
 * One document search, checked once when it is constructed. Authorized private search and the
 * public site ask the same question of different corpora, and the bounds, the matching rule and the
 * snippet are the same question in both: a query the private API accepts and the public site
 * refuses would be a difference in what a reader can find, visible only by trying both.
 */
public record DocumentSearch(String query, String tag, Instant from, Instant to, int offset, int limit) {

    // The query, tag, page and snippet bounds come from the repository authoring foundations
    // record; the offset ceiling comes from the blog browser interface record, which fixes the
    // same 10,000 for the article API and for the page that consumes it. Matching is a literal
    // scan over every document in the tree with no index behind it, so these are the numbers that
    // keep one request's work proportional to one page of results.
    public static final int MAX_QUERY_LENGTH = 200;
    public static final int MAX_TAG_LENGTH = 64;
    public static final int MAX_OFFSET = 10_000;
    public static final int MAX_LIMIT = 100;
    public static final int SNIPPET_LENGTH = 240;

    private static final int SNIPPET_LEAD = 60;

    public DocumentSearch {
        require(query != null, "query must not be null");
        require(tag != null, "tag must not be null");
        require(query.length() <= MAX_QUERY_LENGTH, "query must not exceed " + MAX_QUERY_LENGTH + " characters");
        require(
                tag.codePointCount(0, tag.length()) <= MAX_TAG_LENGTH,
                "tag must not exceed " + MAX_TAG_LENGTH + " Unicode code points");
        require(offset >= 0 && offset <= MAX_OFFSET, "offset must be between 0 and " + MAX_OFFSET);
        require(limit >= 1 && limit <= MAX_LIMIT, "limit must be between 1 and " + MAX_LIMIT);
        require(from == null || to == null || !from.isAfter(to), "from must not be after to");
    }

    /**
     * Names the field in the failure. A null is refused the same way as an out-of-range value
     * rather than through {@code requireNonNull}, because the boundary answers an
     * {@link IllegalArgumentException} with 400 and a {@link NullPointerException} with 500, and a
     * caller that left a parameter out made a bad request rather than finding a server fault.
     */
    private static void require(boolean satisfied, String rule) {
        if (!satisfied) {
            throw new IllegalArgumentException("search is out of bounds: " + rule);
        }
    }

    /**
     * Whether one document belongs in the result. An empty query or tag matches every document
     * rather than none: both arrive from a query string, where a parameter left out and a parameter
     * left blank mean the same thing, and reading either as "match nothing" would answer an
     * unfiltered browse with an empty page.
     */
    public boolean matches(String title, String body, List<String> tags, Instant createdAt) {
        return matchesMetadata(tags, createdAt) && matchesText(title, body);
    }

    /** A creation window starts at {@code from} and ends just before {@code to}. */
    public boolean matchesMetadata(List<String> tags, Instant createdAt) {
        return (tag.isEmpty() || tags.contains(tag))
                && (from == null || !createdAt.isBefore(from))
                && (to == null || createdAt.isBefore(to));
    }

    public boolean matchesText(String title, String body) {
        return query.isEmpty() || title.contains(query) || MarkdownText.visible(body).contains(query);
    }

    /** Takes a window from the filtered result, keeping the tail visible when a filter narrows it. */
    public <T> List<T> page(List<T> matches) {
        int lastWindow = Math.max(0, matches.size() - limit);
        int start = Math.min(offset, lastWindow);
        return matches.stream().skip(start).limit(limit).toList();
    }

    /**
     * The excerpt shown beside a hit, cut around the first occurrence of the query; a metadata-only
     * match starts at the beginning of the reading summary. Both edges are kept outside surrogate
     * pairs, so the excerpt never ends in half of a character the reader would receive as a
     * replacement glyph.
     */
    public String snippet(String title, String markdown) {
        String body = MarkdownText.summary(title, markdown);
        int match = query.isEmpty() ? 0 : Math.max(0, body.indexOf(query));
        return excerpt(body, match, query.length());
    }

    /**
     * Cuts {@link #SNIPPET_LENGTH} characters of {@code body} so that the match at {@code match},
     * {@code matchLength} characters long, keeps up to 60 characters of context before it. Other
     * searches that locate their own match use this cut so that every excerpt follows one rule.
     */
    public static String excerpt(String body, int match, int matchLength) {
        int lead = Math.min(SNIPPET_LEAD, SNIPPET_LENGTH - matchLength);
        int start = Math.max(0, match - lead);
        if (start > 0 && Character.isLowSurrogate(body.charAt(start))) {
            start++;
        }
        int end = Math.min(body.length(), start + SNIPPET_LENGTH);
        if (end < body.length() && end > 0 && Character.isHighSurrogate(body.charAt(end - 1))) {
            end--;
        }
        return body.substring(start, end);
    }
}
