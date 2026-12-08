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
    private final Semaphore capacity = new Semaphore(1);

    public SearchService(SourceCatalog catalog, PageFetcher fetcher, ExerciseExtractor extractor, UrlPolicy policy, ExerciseRegistry registry) {
        this.catalog = catalog;
        this.fetcher = fetcher;
        this.extractor = extractor;
        this.policy = policy;
        this.registry = registry;
    }

    public SearchResult search(SearchRequest request) {
        if (TextSearch.tokens(request.topic()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um assunto específico.");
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
        var sources = catalog.all().stream()
                .filter(source -> TextSearch.normalize(source.subject()).equals(TextSearch.normalize(request.subject())))
                .limit(2).toList();
        if (sources.isEmpty()) {
            return new SearchResult(List.of(), List.of("Ainda não há fontes configuradas para essa matéria."), 0, Instant.now());
        }
        List<String> warnings = new ArrayList<>();
        var exercises = new LinkedHashMap<String, SearchResult.Exercise>();
        int visited = 0;
        for (var source : sources) {
            try {
                var index = fetcher.fetch(URI.create(source.indexUrl()), source);
                visited++;
                var candidates = new LinkedHashSet<URI>();
                for (var link : index.select("a[href]")) {
                    try {
                        var uri = URI.create(link.absUrl("href"));
                        if (policy.isAllowed(uri, source.host()) && uri.getQuery() == null
                                && TextSearch.matches(link.text(), request.topic())
                                && isExerciseLink(link.text(), uri)) {
                            candidates.add(uri);
                        }
                    } catch (IllegalArgumentException ignored) {
                        // Malformed links in third-party HTML are not valid crawl targets.
                    }
                }
                for (var uri : candidates.stream().limit(3).toList()) {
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
                    warnings.add("Nenhuma página relacionada ao assunto foi encontrada no índice de " + source.name() + ".");
                }
            } catch (IOException exception) {
                report(source, exception, warnings);
            }
        }
        LOG.info("Search completed: sources={}, pages={}, exercises={}, warnings={}",
                sources.size(), visited, exercises.size(), warnings.size());
        var items = exercises.values().stream().limit(20).toList();
        registry.remember(items);
        return new SearchResult(items,
                warnings.stream().distinct().toList(), visited, Instant.now());
    }

    private boolean isExerciseLink(String title, URI uri) {
        String description = TextSearch.normalize(title + " " + uri.getPath());
        return description.contains("exercici")
                || description.contains("questoes")
                || description.contains("questao");
    }

    private void report(Source source, IOException exception, List<String> warnings) {
        LOG.warn("Source {} unavailable: {}", source.name(), exception.getMessage());
        warnings.add("Não foi possível coletar uma página de " + source.name() + ". A fonte pode estar indisponível ou limitar acesso.");
    }
}
