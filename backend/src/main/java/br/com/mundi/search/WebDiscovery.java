package br.com.mundi.search;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.UrlPolicy;
import br.com.mundi.extraction.ExerciseExtractor;
import br.com.mundi.extraction.GenericExerciseExtractor;
import br.com.mundi.extraction.PdfExerciseExtractor;
import br.com.mundi.source.Source;
import br.com.mundi.source.SourceCatalog;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class WebDiscovery {
    private static final String ENEM_2024 = "https://download.inep.gov.br/enem/provas_e_gabaritos/2024_PV_impresso_D2_CD7.pdf";
    public record Page(String url, String title, String status) { }
    public record Result(List<SearchResult.Exercise> items, List<Page> pages,
                         List<String> warnings, int visited, String provider) { }
    private final WebSearchClient client;
    private final PageFetcher fetcher;
    private final UrlPolicy policy;
    private final SourceCatalog catalog;
    private final ExerciseExtractor extractor;
    private final GenericExerciseExtractor generic;
    private final PdfExerciseExtractor pdf;

    public WebDiscovery(WebSearchClient client, PageFetcher fetcher, UrlPolicy policy,
                        SourceCatalog catalog, ExerciseExtractor extractor, GenericExerciseExtractor generic) {
        this(client, fetcher, policy, catalog, extractor, generic, new PdfExerciseExtractor());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public WebDiscovery(WebSearchClient client, PageFetcher fetcher, UrlPolicy policy,
                        SourceCatalog catalog, ExerciseExtractor extractor, GenericExerciseExtractor generic,
                        PdfExerciseExtractor pdf) {
        this.client = client;
        this.fetcher = fetcher;
        this.policy = policy;
        this.catalog = catalog;
        this.extractor = extractor;
        this.generic = generic;
        this.pdf = pdf;
    }

    public Result discover(SearchRequest request, long deadline) {
        var items = new LinkedHashMap<String, SearchResult.Exercise>();
        var pages = new ArrayList<Page>();
        var warnings = new ArrayList<String>();
        int visited = 0;
        String provider = "";
        try {
            String query = "exercícios " + request.topic() +
                    (TextSearch.matches(request.topic(), request.subject()) ? "" : " " + request.subject());
            WebSearchClient.Results found;
            try {
                found = client.search(query);
            } catch (IOException exception) {
                warnings.add("A busca na web está indisponível ou atingiu seu limite de consultas. As fontes configuradas continuam disponíveis.");
                found = new WebSearchClient.Results(List.of(), "");
            }
            provider = found.provider();
            var candidates = new LinkedHashMap<String, WebSearchClient.Hit>();
            if (TextSearch.matches(request.subject(), "matematica")
                    && TextSearch.matches(request.topic(), "enem 2024")) {
                candidates.put(ENEM_2024, new WebSearchClient.Hit(ENEM_2024, "INEP — ENEM 2024, segundo dia, caderno azul"));
            }
            found.hits().forEach(hit -> candidates.putIfAbsent(hit.url(), hit));
            if (!candidates.containsKey(ENEM_2024) && !found.provider().isBlank()
                    && candidates.values().stream().filter(this::exerciseHint).count() < 2 && !query.equals("exercícios " + request.topic())
                    && System.nanoTime() < deadline) {
                try {
                    var broader = client.search("exercícios " + request.topic());
                    int previous = candidates.size();
                    broader.hits().forEach(hit -> candidates.putIfAbsent(hit.url(), hit));
                    if (candidates.size() > previous) warnings.add("A busca na web foi ampliada pelo assunto. Confira se as páginas correspondem à matéria desejada.");
                } catch (IOException exception) {
                    warnings.add("Não foi possível ampliar a consulta; os resultados da primeira busca foram preservados.");
                }
            }
            int attempted = 0;
            var ranked = candidates.values().stream().filter(hit -> !irrelevantUrl(hit.url()))
                    .sorted(java.util.Comparator.comparingInt(hit -> exerciseHint(hit) ? 0 : 1)).limit(8).toList();
            for (var hit : ranked) {
                URI uri = URI.create(hit.url());
                try {
                    // Includes DNS validation before a result can become a clickable link or a crawl target.
                    policy.verify(uri, uri.getHost());
                } catch (IOException exception) { continue; }
                String status = "link";
                if (System.nanoTime() < deadline && attempted < 4 && items.size() < 15) {
                    attempted++;
                    Source source = catalog.all().stream().filter(entry -> entry.host().equals(uri.getHost()))
                            .findFirst().orElseGet(() -> new Source(uri.getHost(), uri.getHost(), uri.toString(),
                                    request.subject(), "body", "h1,h2,h3,h4,p", "script,style,nav,footer,aside",
                                    "generic-pt-v1", null, null, List.of()));
                    try {
                        if (uri.getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
                            var extracted = extractPdf(uri, hit.title(), request, deadline, warnings);
                            visited++;
                            extracted.forEach(item -> items.putIfAbsent(item.contentHtml(), item));
                            pages.add(new Page(uri.toString(), hit.title(), extracted.isEmpty() ? "unrecognized" : "extracted"));
                            continue;
                        }
                        var page = fetcher.fetch(uri, source);
                        visited++;
                        var extracted = !TextSearch.matchesApproximately(page.title() + " " + page.body().text(), request.topic())
                                ? List.<SearchResult.Exercise>of() : source.version().equals("generic-pt-v1")
                                ? generic.extract(page, source, uri.toString())
                                : extractor.extract(page, source, uri.toString());
                        for (var item : extracted) items.putIfAbsent(item.contentHtml(), item);
                        status = extracted.isEmpty() ? "unrecognized" : "extracted";
                        if (extracted.isEmpty() && attempted < 4 && System.nanoTime() < deadline
                                && TextSearch.matchesApproximately(page.title() + " " + page.body().text(), request.topic())) {
                            for (var link : page.select("a[href]")) {
                                String target = link.absUrl("href");
                                if (!target.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
                                        || TextSearch.normalize(link.text() + " " + target).contains("gabarito")) continue;
                                attempted++;
                                var pdfUri = URI.create(target);
                                var pdfItems = extractPdf(pdfUri, link.text(), request, deadline, warnings);
                                visited++;
                                pdfItems.forEach(item -> items.putIfAbsent(item.contentHtml(), item));
                                pages.add(new Page(target, link.text(), pdfItems.isEmpty() ? "unrecognized" : "extracted"));
                                break;
                            }
                        }
                    } catch (IOException exception) {
                        status = "unavailable";
                        if (uri.getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"))
                            warnings.add("PDF não extraído: " + exception.getMessage());
                    }
                }
                pages.add(new Page(uri.toString(), hit.title(), status));
            }
            if (pages.isEmpty()) warnings.add("A busca na web não encontrou páginas neste índice para os termos informados. Tente uma expressão mais curta ou sinônimos.");
        } catch (IllegalArgumentException exception) {
            warnings.add("A busca na web está indisponível ou atingiu seu limite de consultas. O catálogo continua disponível; tente novamente mais tarde.");
        }
        return new Result(items.values().stream().limit(15).toList(), List.copyOf(pages),
                List.copyOf(warnings), visited, provider);
    }

    private List<SearchResult.Exercise> extractPdf(URI uri, String title, SearchRequest request,
                                                  long deadline, List<String> warnings) throws IOException {
        policy.verify(uri, uri.getHost());
        boolean seededExam = uri.toString().equals(ENEM_2024) && TextSearch.matches(request.subject(), "matematica");
        String topic = TextSearch.normalize(request.topic());
        if (seededExam) topic = topic.replaceAll("\\benem\\b|\\b2024\\b", "").strip();
        int first = seededExam ? 136 : 1;
        var result = pdf.extract(fetcher.fetchPdf(uri), uri.toString(), title, topic, first, deadline);
        warnings.addAll(result.warnings());
        return result.items();
    }

    private boolean exerciseHint(WebSearchClient.Hit hit) {
        String text = TextSearch.normalize(hit.title() + " " + hit.url());
        return text.matches(".*(exercic|exercise|questoes|questao|quiz|pratica|practice|problem.set|\\.pdf|prova).*");
    }

    private boolean irrelevantUrl(String url) {
        URI uri = URI.create(url);
        String host = uri.getHost();
        String path = uri.getPath();
        return host.matches("(www\\.)?(amazon\\.[a-z.]+|facebook\\.com|instagram\\.com|linkedin\\.com|tiktok\\.com)")
                || path.contains("/tag/") || path.contains("/@");
    }
}
