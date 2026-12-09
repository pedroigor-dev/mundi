package br.com.mundi.search;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.UrlPolicy;
import br.com.mundi.extraction.ExerciseExtractor;
import br.com.mundi.extraction.GenericExerciseExtractor;
import br.com.mundi.pdf.ExerciseRegistry;
import br.com.mundi.source.SourceCatalog;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebDiscoveryTest {
    @Test void writingSearchDoesNotReturnMultipleChoiceQuestions() throws Exception {
        when(catalog.all()).thenReturn(List.of());
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/proposta", "Proposta de redação sobre inclusão digital")), "SearXNG"));
        when(fetcher.fetch(any(), any())).thenReturn(Jsoup.parse("<article><h2>Proposta de redação</h2>"
                + "<p>Escreva uma carta sobre inclusão digital, apresentando seu ponto de vista e propondo ações para melhorar o acesso.</p></article>"));
        var result = discovery.discover(new SearchRequest("Redação", "Inclusão digital"), deadline());
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().extractorVersion()).isEqualTo("essay-v1");
        when(fetcher.fetch(any(), any())).thenReturn(Jsoup.parse("<h2>Questão 1</h2><p>Qual é o conceito de inclusão digital?</p>"));
        assertThat(discovery.discover(new SearchRequest("Redação", "Inclusão digital"), deadline()).items()).isEmpty();
    }
    @org.junit.jupiter.api.Test void visitsDifferentHostsBeforeRepeatedResults() {
        var first = new WebSearchClient.Hit("https://example.org/a", "A");
        var duplicateHost = new WebSearchClient.Hit("https://www.example.org/b", "B");
        var differentHost = new WebSearchClient.Hit("https://university.edu/list.pdf", "C");
        assertThat(WebDiscovery.diversify(List.of(first, duplicateHost, differentHost)))
                .containsExactly(first, differentHost, duplicateHost);
    }
    private final WebSearchClient client = mock(WebSearchClient.class);
    private final PageFetcher fetcher = mock(PageFetcher.class);
    private final UrlPolicy policy = mock(UrlPolicy.class);
    private final SourceCatalog catalog = mock(SourceCatalog.class);
    private final ExerciseExtractor extractor = new ExerciseExtractor();
    private final WebDiscovery discovery = new WebDiscovery(client, fetcher, policy, catalog, extractor, new GenericExerciseExtractor());
    private final SearchRequest request = new SearchRequest("Contabilidade", "balanço patrimonial");

    private long deadline() { return System.nanoTime() + Duration.ofSeconds(20).toNanos(); }

    @Test
    void searchesSubjectOutsideCatalogAndRegistersQuestionsForPdf() throws Exception {
        when(catalog.all()).thenReturn(List.of());
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/contabilidade", "Balanço patrimonial")), "Mwmbl"));
        when(fetcher.fetch(any(), any())).thenReturn(Jsoup.parse("""
                <h2>Questão 1</h2><p>Explique a diferença entre ativo e passivo no balanço patrimonial.</p>
                """));
        var service = new SearchService(catalog, fetcher, extractor, policy, new ExerciseRegistry(), discovery);
        var result = service.search(request);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().sourceName()).isEqualTo("example.org");
        assertThat(result.webPages().getFirst().status()).isEqualTo("extracted");
        assertThat(result.pagesVisited()).isEqualTo(1);
    }

    @Test
    void retainsLinksWhenRobotsBlocksOrPageIsNotAQuestion() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/blocked", "Balanço patrimonial: exercícios"),
                new WebSearchClient.Hit("https://example.org/article", "Balanço patrimonial: artigo")), "Mwmbl"));
        when(fetcher.fetch(eq(URI.create("https://example.org/blocked")), any())).thenThrow(new IOException("robots"));
        when(fetcher.fetch(eq(URI.create("https://example.org/article")), any())).thenReturn(Jsoup.parse("<p>A regular article.</p>"));
        var result = discovery.discover(request, deadline());
        assertThat(result.items()).isEmpty();
        assertThat(result.pages()).extracting(WebDiscovery.Page::status).containsExactly("unavailable", "unrecognized");
    }

    @Test
    void blocksDnsResolvingToPrivateNetworkBeforeFetching() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://internal.example.org/", "Private")), "Mwmbl"));
        doThrow(new IOException("private")).when(policy).verify(any(), anyString());
        assertThat(discovery.discover(request, deadline()).pages()).isEmpty();
        verifyNoInteractions(fetcher);
    }

    @Test
    void queryFallbackIsExplicitAndErrorsDoNotExposeProviderDetails() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(), "Mwmbl"))
                .thenReturn(new WebSearchClient.Results(List.of(new WebSearchClient.Hit("https://example.org/", "Balanço")), "Mwmbl"));
        when(fetcher.fetch(any(), any())).thenReturn(Jsoup.parse("<p>Conteúdo.</p>"));
        var result = discovery.discover(request, deadline());
        // Return no questions, but keep the broader match visible to the user.
        assertThat(result.warnings()).anyMatch(value -> value.contains("ampliada"));
        reset(client);
        when(client.search(anyString())).thenThrow(new IOException("sensitive provider detail"));
        assertThat(discovery.discover(request, deadline()).warnings()).noneMatch(value -> value.contains("sensitive"));
    }

    @Test
    void deadlineReturnsLinksWithoutCrawlingAndNeverSynthesizesQuestions() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/", "Questões de balanço patrimonial")), "Mwmbl"));
        var result = discovery.discover(request, System.nanoTime() - 1);
        assertThat(result.items()).isEmpty();
        assertThat(result.pages().getFirst().status()).isEqualTo("link");
        verifyNoInteractions(fetcher);
    }

    @Test
    void doesNotExtractOffTopicQuestionsReturnedByTheIndex() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/", "Exercícios de balanço patrimonial")), "Mwmbl"));
        when(fetcher.fetch(any(), any())).thenReturn(Jsoup.parse("<h2>Questão 1</h2><p>Calcule a área do triângulo mostrado na figura.</p>"));
        var result = discovery.discover(request, deadline());
        assertThat(result.items()).isEmpty();
        assertThat(result.pages().getFirst().status()).isEqualTo("unrecognized");
    }

    @Test
    void preservesFirstQueryWhenFallbackFails() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/", "Balanço patrimonial")), "Mwmbl"))
                .thenThrow(new IOException("quota"));
        when(fetcher.fetch(any(), any())).thenReturn(Jsoup.parse("<p>Balanço patrimonial.</p>"));
        var result = discovery.discover(request, deadline());
        assertThat(result.pages()).hasSize(1);
        assertThat(result.warnings()).anyMatch(value -> value.contains("preservados"));
    }

    @Test void extractsDirectPdfAndPreservesImportWarnings() throws Exception {
        var pdf = mock(br.com.mundi.extraction.PdfExerciseExtractor.class);
        var engine = new WebDiscovery(client, fetcher, policy, catalog, extractor, new GenericExerciseExtractor(), pdf);
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/exam.pdf", "Prova de balanço patrimonial")), "Mwmbl"));
        when(fetcher.fetchPdf(any())).thenReturn(new byte[]{1});
        var exercise = new SearchResult.Exercise("pdf-id", "Enunciado", "https://example.org/exam.pdf#page=2",
                "Fonte", "Questão 1", "pdf-crop-v1", true, "<img/>", List.of());
        when(pdf.extractPreview(any(), anyString(), anyString(), anyString(), anyInt(), anyLong()))
                .thenReturn(new br.com.mundi.extraction.PdfExerciseExtractor.Result(List.of(exercise), List.of("Revisar recorte")));
        var result = engine.discover(request, deadline());
        assertThat(result.items()).containsExactly(exercise);
        assertThat(result.pages().getFirst().status()).isEqualTo("extracted");
        assertThat(result.warnings()).contains("Revisar recorte");
        verify(fetcher, never()).fetch(any(), any());
    }

    @Test void followsOneRelevantExerciseLinkFromAnUnfamiliarIndex() throws Exception {
        when(catalog.all()).thenReturn(List.of());
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/course", "Balanço patrimonial")), "Mwmbl"));
        when(fetcher.fetch(eq(URI.create("https://example.org/course")), any())).thenReturn(Jsoup.parse(
                "<h1>Balanço patrimonial</h1><a href='/exercicios-balanco-patrimonial'>Exercícios de balanço patrimonial</a>", "https://example.org/course"));
        when(fetcher.fetch(eq(URI.create("https://example.org/exercicios-balanco-patrimonial")), any())).thenReturn(Jsoup.parse(
                "<h2>Questão 1</h2><p>Explique a diferença entre ativo e passivo no balanço patrimonial.</p>"));
        var result = discovery.discover(request, deadline());
        assertThat(result.items()).hasSize(1);
        assertThat(result.visited()).isEqualTo(2);
        assertThat(result.items().getFirst().sourceUrl()).endsWith("/exercicios-balanco-patrimonial");
    }

    @Test void excludesResultsThatMatchOnlyTheWordExercises() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/calculo", "Lista de exercícios de cálculo")), "Mwmbl"));
        var result = discovery.discover(request, deadline());
        assertThat(result.pages()).isEmpty();
        verifyNoInteractions(fetcher);
    }

    @Test void knownListsStillWorkWhenTheSearchIndexFailsWithoutChangingUnknownSubjects() throws Exception {
        var pdf = mock(br.com.mundi.extraction.PdfExerciseExtractor.class);
        var engine = new WebDiscovery(client, fetcher, policy, catalog, extractor, new GenericExerciseExtractor(), pdf);
        when(catalog.all()).thenReturn(List.of());
        when(client.search(anyString())).thenThrow(new IOException("offline"));
        when(fetcher.fetchPdf(any())).thenReturn(new byte[]{1});
        when(pdf.extractPreview(any(), anyString(), anyString(), eq(""), anyInt(), anyLong()))
                .thenReturn(new br.com.mundi.extraction.PdfExerciseExtractor.Result(List.of(), List.of()));
        var result = engine.discover(new SearchRequest("Cálculo II", "Calculo de duas variaveis"), deadline());
        assertThat(result.pages()).extracting(WebDiscovery.Page::url).contains("https://wwwp.fc.unesp.br/~edilaine/calc3_lista1.pdf");
        verify(pdf).extractPreview(any(), anyString(), anyString(), eq(""), anyInt(), anyLong());
    }

    @Test void nullSourceErrorProducesUsefulWarning() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/list.pdf", "Exercícios de balanço patrimonial")), "SearXNG"));
        when(fetcher.fetchPdf(any())).thenThrow(new IOException());
        var result = discovery.discover(request, deadline());
        assertThat(result.warnings()).anyMatch(w -> w.contains("Falha ao ler"));
        assertThat(result.warnings()).noneMatch(w -> w.contains("null"));
    }
}
