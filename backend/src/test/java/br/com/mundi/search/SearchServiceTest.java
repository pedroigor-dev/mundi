package br.com.mundi.search;

import br.com.mundi.source.Source;
import br.com.mundi.source.SourceCatalog;
import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.UrlPolicy;
import br.com.mundi.extraction.ExerciseExtractor;
import java.net.URI;
import java.io.IOException;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SearchServiceTest {
    @Test
    void unknownSubjectSearchesBroadIndexesWithAnExplicitNotice() throws Exception {
        var broad = new Source("Brasil Escola", "example.com", "https://example.com/geografia", "Geografia",
                "article", "h2", ".answer", "1", null, null, List.of());
        when(catalog.all()).thenReturn(List.of(broad));
        when(fetcher.fetch(URI.create(broad.indexUrl()), broad)).thenReturn(Jsoup.parse(
                "<a href='/exercicios-sistema-solar'>Sistema solar</a>", broad.indexUrl()));
        when(fetcher.fetch(URI.create("https://example.com/exercicios-sistema-solar"), broad)).thenReturn(Jsoup.parse(
                "<article><h2>Questão 1</h2><p>Explique a diferença entre um planeta e uma estrela.</p></article>"));
        var result = service.search(new SearchRequest("Astronomia", "sistema solar"));
        assertThat(result.items()).hasSize(1);
        assertThat(result.warnings()).anyMatch(warning -> warning.contains("Matéria fora do catálogo"));
    }

    private final Source source = new Source("Fixture", "example.com", "https://example.com/index", "Matemática",
            "article", "h2", ".answer", "1", null, null, List.of());
    private final SourceCatalog catalog = mock(SourceCatalog.class);
    private final PageFetcher fetcher = mock(PageFetcher.class);
    private final SearchService service = new SearchService(catalog, fetcher, new ExerciseExtractor(), new UrlPolicy(), new br.com.mundi.pdf.ExerciseRegistry());

    @Test
    void followsRelevantLinksDeduplicatesAndPreservesPartialResults() throws Exception {
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("""
                <a href="https://example.com/exercicios-fracoes">Exercícios de frações</a>
                <a href="https://example.com/exercicios-fracoes">Exercícios de frações</a>
                <a href="https://evil.org/exercicios-fracoes">Exercícios de frações</a>
                <a href="https://example.com/exercicios-fracoes-2">Exercícios de frações</a>
                <a href="https://example.com/geometria">Exercícios de geometria</a>
                """, source.indexUrl()));
        when(fetcher.fetch(URI.create("https://example.com/exercicios-fracoes"), source)).thenReturn(Jsoup.parse("""
                <article><h2>Questão 1</h2><p>Calcule a metade de vinte e explique seu raciocínio.</p>
                <h2>Questão 2</h2><p>Calcule a metade de vinte e explique seu raciocínio.</p></article>
                """));
        when(fetcher.fetch(URI.create("https://example.com/exercicios-fracoes-2"), source)).thenThrow(new IOException("Timeout"));
        var response = service.search(new SearchRequest("matematica", "frações"));
        assertThat(response.items()).hasSize(1);
        assertThat(response.pagesVisited()).isEqualTo(2);
        assertThat(response.warnings()).hasSize(1);
        verify(fetcher, times(3)).fetch(any(), eq(source));
    }

    @Test
    void discoversQuestionsEvenWhenLinkDoesNotSayExercises() throws Exception {
        var history = new Source("Fixture", "example.com", "https://example.com/historia", "História",
                "article", "h2", ".answer", "1", null, null, List.of());
        when(catalog.all()).thenReturn(List.of(history));
        when(fetcher.fetch(URI.create(history.indexUrl()), history)).thenReturn(Jsoup.parse("""
                <a href="/questoes-segunda-guerra-mundial/">Questões sobre a Segunda Guerra Mundial</a>
                <a href="/segunda-guerra-mundial/">Resumo sobre a Segunda Guerra Mundial</a>
                <a href="https://evil.org/questoes-segunda-guerra-mundial/">Questões sobre a Segunda Guerra Mundial</a>
                """, history.indexUrl()));
        var questions = URI.create("https://example.com/questoes-segunda-guerra-mundial/");
        when(fetcher.fetch(questions, history)).thenReturn(Jsoup.parse("""
                <article><h2>Questão 1</h2>
                <p>Explique duas consequências da Segunda Guerra Mundial para a Europa.</p></article>
                """));

        var response = service.search(new SearchRequest("História", "Segunda Guerra Mundial"));

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().getFirst().sourceUrl()).isEqualTo(questions.toString());
        assertThat(response.pagesVisited()).isEqualTo(2);
        assertThat(response.warnings()).isEmpty();
        verify(fetcher, times(2)).fetch(any(), eq(history));
    }

    @Test
    void approximateSearchIsExplicitAndExactMatchesTakePriority() throws Exception {
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("""
                <a href="/exercicios-crase">Exercícios de crase</a>
                <a href="/exercicios-frase">Exercícios de frase</a>
                """, source.indexUrl()));
        var crase = URI.create("https://example.com/exercicios-crase");
        when(fetcher.fetch(crase, source)).thenReturn(Jsoup.parse("""
                <article><h2>Questão 1</h2><p>Indique quando devemos utilizar a crase nesta frase.</p></article>
                """));
        var exact = service.search(new SearchRequest("Matemática", "crase"));
        assertThat(exact.items()).hasSize(1);
        assertThat(exact.warnings()).isEmpty();
        verify(fetcher, never()).fetch(URI.create("https://example.com/exercicios-frase"), source);
        var approximate = service.search(new SearchRequest("Matemática", "craze"));
        assertThat(approximate.items()).hasSize(1);
        assertThat(approximate.warnings()).anyMatch(warning -> warning.startsWith("Busca aproximada"));
    }

    @Test
    void correctsUnambiguousSubjectTypoAndWarns() throws Exception {
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("<p>No links</p>"));
        var response = service.search(new SearchRequest("matemtica", "frações"));
        assertThat(response.pagesVisited()).isEqualTo(1);
        assertThat(response.warnings()).anyMatch(warning -> warning.contains("Matéria interpretada como Matemática"));
    }

    @Test
    void capsPageRequestsAndResultCount() throws Exception {
        when(catalog.all()).thenReturn(List.of(source));
        String links = java.util.stream.IntStream.range(0, 10)
                .mapToObj(i -> "<a href='/exercicios-fracoes-" + i + "'>Frações</a>")
                .collect(java.util.stream.Collectors.joining());
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse(links, source.indexUrl()));
        for (int page = 0; page < 3; page++) {
            StringBuilder html = new StringBuilder("<article>");
            for (int question = 1; question <= 16; question++) {
                html.append("<h2>Questão ").append(question).append("</h2><p>Calcule a fração do valor de teste ")
                        .append(page).append(" / ").append(question).append(".</p>");
            }
            when(fetcher.fetch(URI.create("https://example.com/exercicios-fracoes-" + page), source))
                    .thenReturn(Jsoup.parse(html.append("</article>").toString()));
        }
        var response = service.search(new SearchRequest("Matemática", "frações"));
        assertThat(response.items()).hasSize(20);
        assertThat(response.items().stream().map(SearchResult.Exercise::id).distinct()).hasSize(20);
        verify(fetcher, times(3)).fetch(any(), eq(source));
    }

    @Test
    void recoversAfterSourceFailure() throws Exception {
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source))
                .thenThrow(new IOException("Timeout"))
                .thenReturn(Jsoup.parse("<p>No links</p>"));
        var failed = service.search(new SearchRequest("Matemática", "frações"));
        assertThat(failed.items()).isEmpty();
        assertThat(failed.warnings()).anyMatch(warning -> warning.contains("Não foi possível coletar"));
        assertThat(service.search(new SearchRequest("Matemática", "frações")).pagesVisited()).isEqualTo(1);
    }

    @Test
    void rejectsConcurrentSearchAndReleasesCapacity() throws Exception {
        when(catalog.all()).thenReturn(List.of(source));
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenAnswer(invocation -> {
            entered.countDown();
            if (!release.await(5, java.util.concurrent.TimeUnit.SECONDS)) throw new IOException("Test timed out");
            return Jsoup.parse("<p>No links</p>");
        });
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> service.search(new SearchRequest("Matemática", "frações")));
            try {
                assertThat(entered.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.search(new SearchRequest("Matemática", "frações")))
                        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("429");
            } finally {
                release.countDown();
            }
            first.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(service.search(new SearchRequest("Matemática", "frações")).pagesVisited()).isEqualTo(1);
        }
    }

    @Test
    void emptyIndexDoesNotReportNoResultsWhenAnotherIndexHasQuestions() throws Exception {
        var second = new Source("Fixture", "example.com", "https://example.com/second", "Matemática",
                "article", "h2", ".answer", "1", null, null, List.of());
        when(catalog.all()).thenReturn(List.of(source, second));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("<p>No links</p>"));
        when(fetcher.fetch(URI.create(second.indexUrl()), second)).thenReturn(Jsoup.parse(
                "<a href='/exercicios-fracoes'>Frações</a>", second.indexUrl()));
        when(fetcher.fetch(URI.create("https://example.com/exercicios-fracoes"), second)).thenReturn(Jsoup.parse(
                "<article><h2>Questão 1</h2><p>Calcule a metade de vinte e justifique sua resposta.</p></article>"));
        var response = service.search(new SearchRequest("Matemática", "frações"));
        assertThat(response.items()).hasSize(1);
        assertThat(response.warnings()).isEmpty();
    }

    @Test
    void unsupportedSubjectDoesNotAccessNetwork() {
        when(catalog.all()).thenReturn(List.of(source));
        assertThat(service.search(new SearchRequest("Química", "átomos")).warnings()).isNotEmpty();
        verifyNoInteractions(fetcher);
    }
}
