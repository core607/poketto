package io.github.core607.poketto.web.internal;

import io.github.core607.poketto.workspace.WorkspacePublications;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Counts available filter values and orders equal counts by their stable public key. */
final class PublicSearchFacets {
    private static final int MAX_TAG_VALUES = 512;
    private static final int TAGS_SHOWN = 20;
    private static final Comparator<SpaceCount> SPACE_ORDER =
            Comparator.comparingInt(SpaceCount::count).reversed().thenComparing(SpaceCount::space);
    private static final Comparator<TagCount> TAG_ORDER =
            Comparator.comparingInt(TagCount::count).reversed().thenComparing(TagCount::tag);

    private final Map<String, SpaceCount> spaces = new HashMap<>();

    void recordMatch(WorkspacePublications.Publication publication) {
        spaces.compute(
                publication.slug(),
                (slug, previous) -> new SpaceCount(
                        slug, publication.displayName(), previous == null ? 1 : previous.count() + 1));
    }

    Summary summarize(List<PublicSearchWindow.Match> page, PublicSearchBudget budget) {
        List<SpaceCount> spaceCounts = spaces.values().stream().sorted(SPACE_ORDER).toList();
        var tags = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
        for (PublicSearchWindow.Match row : page) {
            budget.checkTime();
            for (String tag : new HashSet<>(row.article().tags())) {
                if (tags.size() == MAX_TAG_VALUES && !tags.containsKey(tag)) {
                    return new Summary(spaceCounts, List.of(), false);
                }
                tags.merge(tag, 1, Integer::sum);
            }
        }
        List<TagCount> tagCounts = tags.entrySet().stream()
                .map(entry -> new TagCount(entry.getKey(), entry.getValue()))
                .sorted(TAG_ORDER)
                .limit(TAGS_SHOWN)
                .toList();
        return new Summary(spaceCounts, tagCounts, true);
    }

    record Summary(List<SpaceCount> spaces, List<TagCount> tags, boolean tagsAvailable) {}

    record SpaceCount(String space, String displayName, int count) {}

    record TagCount(String tag, int count) {}
}
