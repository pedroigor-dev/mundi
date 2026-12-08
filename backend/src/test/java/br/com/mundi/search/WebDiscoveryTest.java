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
                new WebSearchClient.Hit("https://example.org/blocked", "Blocked"),
                new WebSearchClient.Hit("https://example.org/article", "Article")), "Mwmbl"));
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
                new WebSearchClient.Hit("https://example.org/", "Question snippet")), "Mwmbl"));
        var result = discovery.discover(request, System.nanoTime() - 1);
        assertThat(result.items()).isEmpty();
        assertThat(result.pages().getFirst().status()).isEqualTo("link");
        verifyNoInteractions(fetcher);
    }

    @Test
    void doesNotExtractOffTopicQuestionsReturnedByTheIndex() throws Exception {
        when(client.search(anyString())).thenReturn(new WebSearchClient.Results(List.of(
                new WebSearchClient.Hit("https://example.org/", "Exercícios")), "Mwmbl"));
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
}
