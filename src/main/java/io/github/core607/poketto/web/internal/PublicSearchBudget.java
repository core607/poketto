package io.github.core607.poketto.web.internal;

import io.github.core607.poketto.content.PublicArticle;
import java.util.function.LongSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Accounting shared by the scan, result projection, and final publication checks. */
final class PublicSearchBudget {
    private final PublicSiteSearch.Limits limits;
    private final LongSupplier nanos;
    private final long started;
    private int documents;
    private long characters;

    PublicSearchBudget(PublicSiteSearch.Limits limits, LongSupplier nanos) {
        this.limits = limits;
        this.nanos = nanos;
        started = nanos.getAsLong();
    }

    void read(PublicArticle article) {
        checkTime();
        if (++documents > limits.documents()) {
            throw capacity();
        }
        characters += article.body().length();
        if (characters > limits.sourceCharacters()) {
            throw capacity();
        }
    }

    void checkTime() {
        if (nanos.getAsLong() - started > limits.time().toNanos()) {
            throw capacity();
        }
    }

    static ResponseStatusException capacity() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "public-search-capacity");
    }
}
