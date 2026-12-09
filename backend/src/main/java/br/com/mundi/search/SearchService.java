package br.com.mundi.search;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.UrlPolicy;
import br.com.mundi.extraction.ExerciseExtractor;
import br.com.mundi.source.Source;
import br.com.mundi.source.SourceCatalog;
import br.com.mundi.pdf.ExerciseRegistry;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SearchService {
    private static final Logger LOG = LoggerFactory.getLogger(SearchService.class);
    private final SourceCatalog catalog;
    private final PageFetcher fetcher;
    private final ExerciseExtractor extractor;
    private final UrlPolicy policy;
    private final ExerciseRegistry registry;
    private final WebDiscovery discovery;
    private final Semaphore capacity = new Semaphore(1);

    public SearchService(SourceCatalog catalog, PageFetcher fetcher, ExerciseExtractor extractor, UrlPolicy policy, ExerciseRegistry registry) {
        this(catalog, fetcher, extractor, policy, registry, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SearchService(SourceCatalog catalog, PageFetcher fetcher, ExerciseExtractor extractor, UrlPolicy policy,
                         ExerciseRegistry registry, WebDiscovery discovery) {
        this.catalog = catalog;
        this.fetcher = fetcher;
        this.extractor = extractor;
        this.policy = policy;
        this.registry = registry;
        this.discovery = discovery;
    }

    public SearchResult search(SearchRequest request) {
        if (!TextSearch.hasMeaningfulText(request.subject()) || !TextSearch.hasMeaningfulText(request.topic())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Informe uma matéria e um assunto com palavras; apenas números ou símbolos não são suficientes.");
        }
        if (!capacity.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Há uma coleta em andamento. Tente novamente em instantes.");
        }
        try {
            return collect(request);
        } finally {
            capacity.release();
        }
    }

    private SearchResult collect(SearchRequest request) {
        List<String> warnings = new ArrayList<>();
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(65).toNanos();
        var web = discovery == null ? new WebDiscovery.Result(List.of(), List.of(), List.of(), 0, "")
                : discovery.discover(request, System.nanoTime() + java.time.Duration.ofSeconds(40).toNanos());
        warnings.addAll(web.warnings());
        var sources = catalog.all().stream()
                .filter(source -> matchesSubject(source, request.subject()))
                .toList();
        if (SearchQueries.isEssay(request)) sources = List.of();
        if (sources.isEmpty() && !SearchQueries.isEssay(request)) {
            var subjects = catalog.all().stream().map(Source::subject).distinct()
                    .filter(subject -> TextSearch.matchesApproximately(subject, request.subject())).toList();
            if (subjects.size() == 1) {
                String corrected = subjects.getFirst();
                sources = catalog.all().stream().filter(source -> source.subject().equals(corrected)).toList();
                warnings.add("Matéria interpretada como " + corrected + ". Confira se era essa a sua intenção.");
            }
        }
        if (sources.isEmpty() && discovery == null && !SearchQueries.isEssay(request)) {
            // Unknown subjects can still match a topic in the broad publisher indexes.
            sources = catalog.all().stream()
                    .filter(source -> source.name().equals("Brasil Escola")).toList();
            warnings.add("Matéria fora do catálogo: a busca será feita pelo assunto em outras áreas. Confira a pertinência das questões.");
        }
        var exercises = new LinkedHashMap<String, SearchResult.Exercise>();
        web.items().forEach(item -> exercises.putIfAbsent(item.contentHtml(), item));
        List<String> coverageWarnings = new ArrayList<>();
        int visited = web.visited();
        var visitedIndexes = new LinkedHashSet<String>();
        var visitedPages = new LinkedHashSet<URI>();
        for (var source : sources) {
            if (exercises.size() >= 20) break;
            if (System.nanoTime() >= deadline) {
                warnings.add("A busca atingiu o tempo disponível. Algumas fontes não foram consultadas; os resultados podem estar incompletos.");
                break;
            }
            if (!visitedIndexes.add(source.indexUrl())) continue;
            try {
                var index = fetcher.fetch(URI.create(source.indexUrl()), source);
                visited++;
                var navigation = source.discovery();
                String topic = navigation == null ? request.topic()
                        : navigation.topicAliases().getOrDefault(TextSearch.normalize(request.topic()), request.topic());
                boolean broad = navigation != null && navigation.broadTopics().stream()
                        .anyMatch(value -> TextSearch.normalize(value).equals(TextSearch.normalize(request.topic())));
                // Some discipline pages contain questions as well as links to other disciplines.
                // Match the title, not the whole navigation text, to avoid off-topic exercises.
                if (navigation != null && (broad || TextSearch.matchesApproximately(index.title(), topic))) {
                    extractor.extract(index, source, source.indexUrl()).forEach(
                            exercise -> exercises.putIfAbsent(exercise.contentHtml(), exercise));
                    visitedPages.add(URI.create(source.indexUrl()));
                }
                var candidates = new LinkedHashSet<URI>();
                var approximate = new LinkedHashSet<URI>();
                var specificity = new java.util.HashMap<URI, Long>();
                for (var link : index.select(navigation == null ? "a[href]" : navigation.linkSelector())) {
                    try {
                        var uri = URI.create(link.absUrl("href"));
                        if (policy.isAllowed(uri, source.host()) && uri.getQuery() == null
                                && (navigation != null || isExerciseLink(link.text(), uri))) {
                            String title = link.text() + " " + uri.getPath() + (navigation == null ? "" : " " + source.subject());
                            specificity.put(uri, TextSearch.tokens(link.text()).stream()
                                    .filter(word -> !word.startsWith("exercici") && !word.startsWith("quest"))
                                    .count());
                            if (broad || TextSearch.matches(title, topic)) {
                                candidates.add(uri);
                            } else if (TextSearch.matchesApproximately(title, topic)) {
                                approximate.add(uri);
                            }
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Malformed links in third-party HTML are not valid crawl targets.
                    }
                }
                if (candidates.isEmpty() && !approximate.isEmpty()) {
                    candidates.addAll(approximate);
                    warnings.add("Busca aproximada: encontramos títulos parecidos com o assunto digitado. Confira se correspondem ao que você procura.");
                }
                long closest = candidates.stream().mapToLong(uri -> specificity.getOrDefault(uri, Long.MAX_VALUE))
                        .min().orElse(Long.MAX_VALUE);
                for (var uri : candidates.stream()
                        .filter(uri -> navigation == null || broad || specificity.getOrDefault(uri, Long.MAX_VALUE) == closest)
                        .limit(3).toList()) {
                    if (exercises.size() >= 20 || System.nanoTime() >= deadline) break;
                    if (!visitedPages.add(uri)) continue;
                    try {
                        var page = fetcher.fetch(uri, source);
                        visited++;
                        var extracted = extractor.extract(page, source, uri.toString());
                        extracted.forEach(exercise -> exercises.putIfAbsent(exercise.contentHtml(), exercise));
                        if (extracted.isEmpty()) {
                            warnings.add("Não foi possível extrair questões de " + uri.getPath() + ".");
                        }
                    } catch (IOException exception) {
                        report(source, exception, warnings);
                    }
                }
                if (candidates.isEmpty()) {
                    coverageWarnings.add("Nenhuma página relacionada ao assunto foi encontrada no índice de " + source.name() + ".");
                }
            } catch (IOException exception) {
                report(source, exception, warnings);
            }
        }
        if (exercises.isEmpty()) {
            warnings.addAll(coverageWarnings);
        }
        LOG.info("Search completed: sources={}, pages={}, exercises={}, warnings={}",
                sources.size(), visited, exercises.size(), warnings.size());
        var items = exercises.values().stream().limit(20).toList();
        registry.remember(items);
        return new SearchResult(items,
                warnings.stream().distinct().toList(), visited, Instant.now(), web.pages(), web.provider());
    }

    private boolean isExerciseLink(String title, URI uri) {
        String description = TextSearch.normalize(title + " " + uri.getPath());
        return description.contains("exercici")
                || description.contains("questoes")
                || description.contains("questao");
    }

    private boolean matchesSubject(Source source, String subject) {
        String normalized = TextSearch.normalize(subject);
        return TextSearch.normalize(source.subject()).equals(normalized)
                || source.discovery() != null && source.discovery().subjectAliases().stream()
                    .anyMatch(alias -> TextSearch.normalize(alias).equals(normalized));
    }

    private void report(Source source, IOException exception, List<String> warnings) {
        LOG.warn("Source {} unavailable: {}", source.name(), exception.getMessage());
        warnings.add("Não foi possível coletar uma página de " + source.name() + ". A fonte pode estar indisponível ou limitar acesso.");
    }
}
