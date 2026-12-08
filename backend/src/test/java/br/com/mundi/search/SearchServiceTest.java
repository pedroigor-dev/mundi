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
    void unsupportedSubjectDoesNotAccessNetwork() {
        when(catalog.all()).thenReturn(List.of(source));
        assertThat(service.search(new SearchRequest("Química", "átomos")).warnings()).isNotEmpty();
        verifyNoInteractions(fetcher);
    }
}
