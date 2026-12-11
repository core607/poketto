package io.github.core607.poketto.web.internal;

import io.github.core607.poketto.content.DocumentSearch;
import io.github.core607.poketto.content.PublicArticle;
import io.github.core607.poketto.workspace.WorkspacePublications;

/** Filters inspect only articles already admitted to a website snapshot. */
record PublicSearchFilters(DocumentSearch documents, String space, PublicSearchOrder order, boolean facets) {
    boolean accepts(WorkspacePublications.Publication publication, PublicArticle article) {
        return (space.isEmpty() || !space.equals(publication.slug()))
                && documents.matchesMetadata(article.tags(), article.createdAt())
                && documents.matchesText(article.title(), article.body());
    }
}
