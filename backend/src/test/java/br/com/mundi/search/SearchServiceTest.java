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
    void unsupportedSubjectDoesNotAccessNetwork() {
        when(catalog.all()).thenReturn(List.of(source));
        assertThat(service.search(new SearchRequest("Química", "átomos")).warnings()).isNotEmpty();
        verifyNoInteractions(fetcher);
    }
}
