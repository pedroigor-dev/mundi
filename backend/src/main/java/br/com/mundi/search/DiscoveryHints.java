package br.com.mundi.search;

import java.util.List;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;

/** Optional, reviewed starting URLs; never a whitelist of accepted subjects. */
final class DiscoveryHints {
    record Seed(String url, String title) { }
    record Topic(String name, List<String> aliases, List<Seed> seeds) { }
    record Plan(String topic, List<Seed> seeds) { }
    private static final List<Topic> TOPICS = load();

    private DiscoveryHints() { }

    static Plan plan(SearchRequest request) {
        String input = request.topic();
        for (var entry : TOPICS) {
            boolean match = entry.aliases().stream().anyMatch(alias ->
                    TextSearch.tokens(alias).size() == TextSearch.tokens(input).size()
                            && TextSearch.matchesApproximately(alias, input));
            // "Vetores" in programming means arrays, not vector algebra.
            boolean programming = TextSearch.normalize(request.subject())
                    .matches(".*(programa|python|javascript|algoritmo|informatica).*");
            if (match && !(programming && entry.name().contains("vetores"))) {
                return new Plan(entry.name(), entry.seeds());
            }
        }
        return new Plan(input, List.of());
    }

    private static List<Topic> load() {
        try (var stream = new ClassPathResource("discovery-hints.json").getInputStream()) {
            return List.of(new ObjectMapper().readValue(stream, Topic[].class));
        } catch (Exception exception) {
            throw new IllegalStateException("Invalid discovery hints configuration", exception);
        }
    }
}
