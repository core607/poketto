package io.github.core607.poketto.web.internal;

import io.github.core607.poketto.content.DocumentSearch;
import io.github.core607.poketto.content.PublicArticle;
import io.github.core607.poketto.workspace.WorkspacePublications;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Keeps the requested prefix of the ordered hits while counting matches in the full scan. */
final class PublicSearchWindow {
    private final PublicSearchFilters filters;
    private final DocumentSearch documents;
    private final Comparator<Match> order;
    private final PriorityQueue<Match> selected;
    private final int windowEnd;
    private final PublicSearchFacets facets;
    private int total;

    PublicSearchWindow(PublicSearchFilters filters) {
        this.filters = filters;
        documents = filters.documents();
        order = filters.order().comparator();
        selected = new PriorityQueue<>(order.reversed());
        windowEnd = documents.offset() + documents.limit();
        facets = filters.facets() ? new PublicSearchFacets() : null;
    }

    void read(
            WorkspacePublications.Publication publication, List<PublicArticle> articles, PublicSearchBudget budget) {
        for (PublicArticle article : articles) {
            budget.read(article);
            if (!filters.accepts(publication, article)) {
                continue;
            }
            total++;
            if (facets != null) {
                facets.recordMatch(publication);
            }
            select(new Match(publication, article));
        }
    }

    PublicSiteSearch.Page finish(PublicSearchBudget budget) {
        List<Match> ordered = selected.stream().sorted(order).toList();
        List<Match> page = documents.page(ordered);
        List<PublicSiteSearch.Result> items = page.stream()
                .map(match -> result(match, budget))
                .toList();
        PublicSearchFacets.Summary summary = facets == null ? null : facets.summarize(page, budget);
        return new PublicSiteSearch.Page(
                items, total, documents.offset(), documents.limit(), windowEnd <= total, summary);
    }

    private void select(Match match) {
        if (selected.size() < windowEnd) {
            selected.add(match);
        } else if (order.compare(match, selected.element()) < 0) {
            selected.remove();
            selected.add(match);
        }
    }

    private PublicSiteSearch.Result result(Match match, PublicSearchBudget budget) {
        budget.checkTime();
        PublicArticle article = match.article();
        WorkspacePublications.Publication publication = match.publication();
        return new PublicSiteSearch.Result(
                publication.slug(),
                publication.displayName(),
                PublicDocumentSummary.of(
                        article, documents.snippet(article.title(), article.body()), publication.authorName()));
    }

    record Match(WorkspacePublications.Publication publication, PublicArticle article) {}
}
