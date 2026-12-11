package io.github.core607.poketto.web.internal;

import io.github.core607.poketto.content.PublicArticle;
import java.util.Comparator;

enum PublicSearchOrder {
    NEWEST,
    OLDEST,
    UPDATED;

    static PublicSearchOrder parse(String value) {
        return switch (value) {
            case "oldest" -> OLDEST;
            case "updated" -> UPDATED;
            default -> NEWEST;
        };
    }

    Comparator<PublicSearchWindow.Match> comparator() {
        Comparator<PublicArticle> byCreation = Comparator.comparing(PublicArticle::createdAt);
        Comparator<PublicArticle> byDate = switch (this) {
            case NEWEST -> byCreation.reversed();
            case OLDEST -> byCreation.reversed();
            case UPDATED -> Comparator.comparing(PublicArticle::updatedAt).reversed();
        };
        return Comparator.comparing(PublicSearchWindow.Match::article, byDate)
                .thenComparing(match -> match.publication().slug())
                .thenComparing(match -> match.article().route());
    }
}
