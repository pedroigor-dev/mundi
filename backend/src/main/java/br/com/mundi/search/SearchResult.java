package br.com.mundi.search;

import java.time.Instant;
import java.util.List;

public record SearchResult(List<Exercise> items, List<String> warnings, int pagesVisited, Instant fetchedAt,
                           List<WebDiscovery.Page> webPages, String searchProvider) {
    public SearchResult(List<Exercise> items, List<String> warnings, int pagesVisited, Instant fetchedAt) {
        this(items, warnings, pagesVisited, fetchedAt, List.of(), "");
    }
    public record Exercise(String id, String prompt, String sourceUrl, String sourceName,
                           String sourceTitle, String extractorVersion, boolean requiresImage,
                           String contentHtml, List<String> mediaIssues, String language, String originalId) {
        public Exercise(String id, String prompt, String sourceUrl, String sourceName,
                        String sourceTitle, String extractorVersion, boolean requiresImage,
                        String contentHtml, List<String> mediaIssues) {
            this(id, prompt, sourceUrl, sourceName, sourceTitle, extractorVersion, requiresImage,
                    contentHtml, mediaIssues, "pt-BR", id);
        }
    }
}
