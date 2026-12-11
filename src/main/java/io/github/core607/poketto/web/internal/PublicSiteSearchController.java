package io.github.core607.poketto.web.internal;

import io.github.core607.poketto.content.DocumentSearch;
import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(name = "poketto.workspace.catalog.enabled", havingValue = "true", matchIfMissing = true)
class PublicSiteSearchController {
    private final PublicSiteSearch search;

    PublicSiteSearchController(PublicSiteSearch search) {
        this.search = search;
    }

    @GetMapping("/api/public/search")
    ResponseEntity<PublicSiteSearch.Page> search(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "") String tag,
            @RequestParam(defaultValue = "") String space,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "false") boolean facets,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "12") int limit) {
        var documents = new DocumentSearch(query, tag, from, to, offset, limit);
        var filters = new PublicSearchFilters(documents, space, PublicSearchOrder.parse(sort), facets);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(search.search(filters));
    }
}
