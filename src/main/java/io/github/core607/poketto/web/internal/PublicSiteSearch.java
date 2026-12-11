package io.github.core607.poketto.web.internal;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.core607.poketto.content.ContentRepositoryException;
import io.github.core607.poketto.content.DocumentSearch;
import io.github.core607.poketto.content.PublicContentSnapshot;
import io.github.core607.poketto.content.PublicContentSnapshots;
import io.github.core607.poketto.workspace.WorkspacePublications;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.function.LongSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Complete, bounded searches over current website snapshots; no request fetches remote Git. */
final class PublicSiteSearch {
    private final WorkspacePublications publications;
    private final PublicContentSnapshots snapshots;
    private final Limits limits;
    private final LongSupplier nanos;
    private final Timer scanTime;
    private final Semaphore searches = new Semaphore(2);

    PublicSiteSearch(WorkspacePublications publications, PublicContentSnapshots snapshots, Timer scanTime) {
        this(
                publications,
                snapshots,
                new Limits(256, 100_000, 64L * 1024 * 1024, Duration.ofSeconds(5)),
                System::nanoTime,
                scanTime);
    }

    PublicSiteSearch(
            WorkspacePublications publications, PublicContentSnapshots snapshots, Limits limits, LongSupplier nanos) {
        this(publications, snapshots, limits, nanos, null);
    }

    private PublicSiteSearch(
            WorkspacePublications publications,
            PublicContentSnapshots snapshots,
            Limits limits,
            LongSupplier nanos,
            Timer scanTime) {
        this.publications = publications;
        this.snapshots = snapshots;
        this.limits = limits;
        this.nanos = nanos;
        this.scanTime = scanTime;
    }

    Page search(String query, int offset, int limit) {
        return search(new PublicSearchFilters(
                new DocumentSearch(query, "", null, null, offset, limit), "", PublicSearchOrder.NEWEST, false));
    }

    Page search(PublicSearchFilters filters) {
        if (!searches.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "public-search-busy");
        }
        try {
            Timer.Sample sample = scanTime == null ? null : Timer.start();
            Page page = scan(filters, new PublicSearchBudget(limits, nanos));
            if (sample != null) {
                sample.stop(scanTime);
            }
            return page;
        } finally {
            searches.release();
        }
    }

    private Page scan(PublicSearchFilters filters, PublicSearchBudget budget) {
        List<WorkspacePublications.Publication> spaces = catalogue(budget);
        var sources = new ArrayList<Source>();
        var window = new PublicSearchWindow(filters);
        for (WorkspacePublications.Publication space : spaces) {
            budget.checkTime();
            var source = new Source(space, snapshots.current(space.workspaceId()));
            sources.add(source);
            window.read(space, source.snapshot().articles(), budget);
        }
        Page page = window.finish(budget);
        validate(sources, spaces, budget);
        return page;
    }

    private List<WorkspacePublications.Publication> catalogue(PublicSearchBudget budget) {
        return PublishedSpaces.all(publications, limits.spaces(), budget::checkTime, PublicSearchBudget::capacity);
    }

    private void validate(
            List<Source> sources, List<WorkspacePublications.Publication> spaces, PublicSearchBudget budget) {
        if (!catalogue(budget).equals(spaces)) {
            throw changed();
        }
        for (Source source : sources) {
            budget.checkTime();
            snapshots.withCurrent(source.publication().workspaceId(), current -> {
                // Within one commit the public set only grows as scheduled articles fall due.
                if (!current.commit().equals(source.snapshot().commit())
                        || current.articles().size()
                                != source.snapshot().articles().size()) {
                    throw changed();
                }
                return null;
            });
        }
        budget.checkTime();
    }

    private static ContentRepositoryException changed() {
        return new ContentRepositoryException("Public search corpus changed; repeat the query");
    }

    record Page(
            List<Result> items,
            int total,
            int offset,
            int limit,
            boolean hasMore,
            @JsonInclude(JsonInclude.Include.NON_NULL) PublicSearchFacets.Summary facets) {}

    record Result(String space, @JsonProperty("displayName") String spaceName, PublicDocumentSummary document) {}

    record Limits(int spaces, int documents, long sourceCharacters, Duration time) {
        Limits {
            if (spaces < 1) {
                throw new IllegalArgumentException("Search space limit must be positive");
            }
            if (documents < 1) {
                throw new IllegalArgumentException("Search document limit must be positive");
            }
            if (sourceCharacters < 1) {
                throw new IllegalArgumentException("Search source limit must be positive");
            }
            if (time.isNegative() || time.isZero()) {
                throw new IllegalArgumentException("Search deadline must be positive");
            }
        }
    }

    private record Source(WorkspacePublications.Publication publication, PublicContentSnapshot snapshot) {}
}
