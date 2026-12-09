package br.com.mundi.search;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.UrlPolicy;
import br.com.mundi.crawl.SourceFailure;
import br.com.mundi.extraction.ExerciseExtractor;
import br.com.mundi.extraction.GenericExerciseExtractor;
import br.com.mundi.extraction.PdfExerciseExtractor;
import br.com.mundi.extraction.EssayProposalExtractor;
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
    private final EssayProposalExtractor essays = new EssayProposalExtractor();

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
        boolean essay = SearchQueries.isEssay(request);
        if (essay) warnings.add("Busca de propostas de redação: extraímos o comando e os textos de apoio reconhecidos. Redações prontas e dicas ficam como links de consulta.");
        var plan = DiscoveryHints.plan(request);
        var effective = new SearchRequest(request.subject(), plan.topic());
        var seedUrls = plan.seeds().stream().map(DiscoveryHints.Seed::url).collect(java.util.stream.Collectors.toSet());
        if (!TextSearch.normalize(plan.topic()).equals(TextSearch.normalize(request.topic())))
            warnings.add("Assunto interpretado como " + plan.topic() + ". Confira se corresponde ao que você pediu.");
        if (!plan.seeds().isEmpty())
            warnings.add("A busca inclui listas públicas de referência para este assunto, além do índice da web.");
        try {
            var queries = SearchQueries.forRequest(effective);
            String query = queries.getFirst();
            WebSearchClient.Results found;
            try {
                found = client.search(query);
            } catch (IOException exception) {
                warnings.add("A busca na web está indisponível ou atingiu seu limite de consultas. As fontes configuradas continuam disponíveis.");
                found = new WebSearchClient.Results(List.of(), "");
            }
            provider = found.provider();
            warnings.addAll(found.warnings());
            var candidates = new LinkedHashMap<String, WebSearchClient.Hit>();
            plan.seeds().forEach(seed -> candidates.put(seed.url(), new WebSearchClient.Hit(seed.url(), seed.title())));
            if (TextSearch.matches(request.subject(), "matematica")
                    && TextSearch.matches(request.topic(), "enem 2024")) {
                candidates.put(ENEM_2024, new WebSearchClient.Hit(ENEM_2024, "INEP — ENEM 2024, segundo dia, caderno azul"));
            }
            found.hits().forEach(hit -> candidates.putIfAbsent(hit.url(), hit));
            for (String alternative : queries.subList(1, queries.size())) {
                if (!seedUrls.isEmpty() || candidates.containsKey(ENEM_2024) || found.provider().isBlank()
                        || System.nanoTime() >= deadline) break;
                try {
                    var broader = client.search(alternative);
                    warnings.addAll(broader.warnings());
                    if (!provider.equals(broader.provider())) provider = broader.provider();
                    int previous = candidates.size();
                    broader.hits().forEach(hit -> candidates.putIfAbsent(hit.url(), hit));
                    if (candidates.size() > previous) warnings.add("A busca na web foi ampliada pelo assunto. Confira se as páginas correspondem à matéria desejada.");
                } catch (IOException exception) {
                    warnings.add("Não foi possível ampliar a consulta; os resultados da primeira busca foram preservados.");
                    break;
                }
            }
            int attempted = 0;
            var ranked = diversify(candidates.values().stream().filter(hit -> !irrelevantUrl(hit.url()))
                    .filter(hit -> seedUrls.contains(hit.url()) || hit.url().equals(ENEM_2024)
                            || TextSearch.tokens(effective.topic()).stream().anyMatch(word ->
                            TextSearch.matchesApproximately(hit.title() + " " + hit.url(), word)))
                    .sorted(java.util.Comparator.comparingInt((WebSearchClient.Hit hit) ->
                            seedUrls.contains(hit.url()) ? -100 : -rank(hit, effective.topic()) - (essay ? essayRank(hit) : 0)))
                    .toList()).stream()
                    .sorted(java.util.Comparator.comparingInt(hit -> seedUrls.contains(hit.url()) ? -1 : 0))
                    .limit(16).toList();
            for (var hit : ranked) {
                URI uri = URI.create(hit.url());
                try {
                    // Includes DNS validation before a result can become a clickable link or a crawl target.
                    policy.verify(uri, uri.getHost());
                } catch (IOException exception) { continue; }
                String status = "link";
                if (System.nanoTime() < deadline && attempted < 8 && items.size() < 20) {
                    attempted++;
                    Source source = catalog.all().stream().filter(entry -> entry.host().equals(uri.getHost()))
                            .findFirst().orElseGet(() -> new Source(uri.getHost(), uri.getHost(), uri.toString(),
                                    request.subject(), "body", "h1,h2,h3,h4,p", "script,style,nav,footer,aside",
                                    "generic-pt-v1", null, null, List.of()));
                    try {
                        if (uri.getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
                            if (essay) {
                                pages.add(new Page(uri.toString(), hit.title(), "unrecognized"));
                                continue; // Numbered exam extraction does not preserve essay support-text boundaries yet.
                            }
                            var extracted = extractPdf(uri, hit.title(), effective, deadline, warnings, seedUrls.contains(uri.toString()));
                            visited++;
                            extracted.stream().limit(seedUrls.size() > 1 ? 10 : 20)
                                    .forEach(item -> items.putIfAbsent(item.contentHtml(), item));
                            pages.add(new Page(uri.toString(), hit.title(), extracted.isEmpty() ? "unrecognized" : "extracted"));
                            continue;
                        }
                        var page = fetcher.fetch(uri, source);
                        visited++;
                        var extracted = extractHtml(page, source, uri.toString(), effective);
                        for (var item : extracted) items.putIfAbsent(item.contentHtml(), item);
                        status = extracted.isEmpty() ? "unrecognized" : "extracted";
                        if (extracted.isEmpty() && attempted < 8 && System.nanoTime() < deadline
                                && topicMatches(page.title() + " " + page.body().text(), effective)) {
                            for (var link : page.select("a[href]")) {
                                String target = link.absUrl("href");
                                String label = TextSearch.normalize(link.text() + " " + target);
                                boolean isPdf = target.toLowerCase(java.util.Locale.ROOT).contains(".pdf");
                                if (essay && isPdf) continue;
                                if (label.matches(".*(gabarito|resoluc|soluc).*")
                                        || (!isPdf && !(exerciseHint(new WebSearchClient.Hit(target, link.text()))
                                        && topicMatches(label, effective)))) continue;
                                URI child;
                                try { child = WebSearchClient.normalizeUrl(target); }
                                catch (IllegalArgumentException invalid) { continue; }
                                if (child.equals(uri)) continue;
                                attempted++;
                                List<SearchResult.Exercise> childItems;
                                if (isPdf) {
                                    childItems = extractPdf(child, link.text(), effective, deadline, warnings, false);
                                } else {
                                    var childSource = new Source(child.getHost(), child.getHost(), child.toString(),
                                            request.subject(), "body", "h1,h2,h3,h4,p", "script,style,nav,footer,aside",
                                            "generic-pt-v1", null, null, List.of());
                                    var childPage = fetcher.fetch(child, childSource);
                                    childItems = extractHtml(childPage, childSource, child.toString(), effective);
                                }
                                visited++;
                                childItems.forEach(item -> items.putIfAbsent(item.contentHtml(), item));
                                pages.add(new Page(child.toString(), link.text(), childItems.isEmpty() ? "unrecognized" : "extracted"));
                                break;
                            }
                        }
                    } catch (IOException exception) {
                        status = "unavailable";
                        if (uri.getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"))
                            warnings.add("PDF não extraído: " + SourceFailure.describe(exception));
                    }
                }
                pages.add(new Page(uri.toString(), hit.title(), status));
            }
            if (pages.isEmpty()) warnings.add("A busca na web não encontrou páginas neste índice para os termos informados. Tente uma expressão mais curta ou sinônimos.");
        } catch (IllegalArgumentException exception) {
            warnings.add("A busca na web está indisponível ou atingiu seu limite de consultas. O catálogo continua disponível; tente novamente mais tarde.");
        }
        return new Result(items.values().stream().limit(20).toList(), List.copyOf(pages),
                List.copyOf(warnings), visited, provider);
    }

    private List<SearchResult.Exercise> extractHtml(org.jsoup.nodes.Document page, Source source, String url, SearchRequest request) {
        if (SearchQueries.isEssay(request)) return essays.extract(page, source, url, request.topic());
        if (!TextSearch.matchesApproximately(page.title() + " " + page.body().text(), request.topic())) return List.of();
        return source.version().equals("generic-pt-v1") ? generic.extract(page, source, url) : extractor.extract(page, source, url);
    }

    private boolean topicMatches(String text, SearchRequest request) {
        return SearchQueries.isEssay(request) ? EssayProposalExtractor.matchesTopic(text, request.topic())
                : TextSearch.matchesApproximately(text, request.topic());
    }

    private int essayRank(WebSearchClient.Hit hit) {
        String text = TextSearch.normalize(hit.title() + " " + hit.url());
        int score = text.contains("redacao") ? 30 : 0;
        if (text.contains("proposta")) score += 35;
        if (text.contains("motivadores")) score += 15;
        if (text.matches(".*(redacoes.prontas|redacao.pronta|redacao.modelo).*")) score -= 30;
        if (URI.create(hit.url()).getPath().endsWith(".pdf")) score -= 50;
        return score;
    }

    private List<SearchResult.Exercise> extractPdf(URI uri, String title, SearchRequest request,
                                                  long deadline, List<String> warnings, boolean reviewedList) throws IOException {
        policy.verify(uri, uri.getHost());
        boolean seededExam = uri.toString().equals(ENEM_2024) && TextSearch.matches(request.subject(), "matematica");
        String topic = TextSearch.normalize(request.topic());
        if (seededExam) topic = topic.replaceAll("\\benem\\b|\\b2024\\b", "").strip();
        if (reviewedList) topic = ""; // Exact-topic reviewed lists need not repeat their chapter title in every problem.
        int first = seededExam ? 136 : 1;
        byte[] bytes = fetcher.fetchPdf(uri);
        var result = seededExam ? pdf.extract(bytes, uri.toString(), title, topic, first, deadline)
                : pdf.extractPreview(bytes, uri.toString(), title, topic, first, deadline);
        warnings.addAll(result.warnings());
        return result.items();
    }

    private boolean exerciseHint(WebSearchClient.Hit hit) {
        String text = TextSearch.normalize(hit.title() + " " + hit.url());
        return text.matches(".*(exercic|exercise|questoes|questao|quiz|pratica|practice|problem.set|\\.pdf|prova|redacao).*");
    }

    private int rank(WebSearchClient.Hit hit, String topic) {
        int score = exerciseHint(hit) ? 2 : 0;
        if (TextSearch.normalize(hit.title()).matches(".*\\b(lista|exercicios|questoes|simulado|prova)\\b.*")) score += 14;
        if (URI.create(hit.url()).getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) score += 12;
        String description = hit.title() + " " + hit.url();
        for (String word : TextSearch.tokens(topic)) {
            if (TextSearch.matchesApproximately(description, word)) score += 10;
        }
        return score;
    }

    static List<WebSearchClient.Hit> diversify(List<WebSearchClient.Hit> ranked) {
        var firstByHost = new ArrayList<WebSearchClient.Hit>();
        var remaining = new ArrayList<WebSearchClient.Hit>();
        var hosts = new java.util.HashSet<String>();
        for (var hit : ranked) {
            String host = URI.create(hit.url()).getHost().replaceFirst("^www\\.", "");
            (hosts.add(host) ? firstByHost : remaining).add(hit);
        }
        firstByHost.addAll(remaining);
        return List.copyOf(firstByHost);
    }

    private boolean irrelevantUrl(String url) {
        URI uri = URI.create(url);
        String host = uri.getHost();
        String path = uri.getPath();
        return host.matches("(www\\.)?(amazon\\.[a-z.]+|facebook\\.com|instagram\\.com|linkedin\\.com|tiktok\\.com)")
                || path.contains("/tag/") || path.contains("/@");
    }
}
