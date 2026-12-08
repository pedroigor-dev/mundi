package br.com.mundi.translation;

import br.com.mundi.pdf.ExerciseRegistry;
import br.com.mundi.search.SearchResult.Exercise;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TranslationServiceTest {
    private final TranslationClient client = mock(TranslationClient.class);
    private final ExerciseRegistry registry = new ExerciseRegistry();
    private final TranslationService service = new TranslationService(client, registry);

    @Test
    void preservesMediaMathAndOriginalAndEscapesModelOutput() {
        var original = new Exercise("id", "Enunciado de teste", "https://example.com/q", "Fonte", "Título", "1", true,
                "<p>Calcule a área.</p><math><mi>xy</mi><mn>20</mn></math>"
                + "<img src='https://example.com/a.png' alt='figura'><p>a)</p><p>20</p>", List.of());
        registry.remember(List.of(original));
        when(client.translate(List.of("Matemática", "Calcule a área."), "pt-en"))
                .thenReturn(List.of("Mathematics", "Calculate the area. <script>alert(1)</script>"));
        var result = service.translate(List.of("id"), List.of("Matemática"));
        var item = result.items().getFirst();
        var body = Jsoup.parseBodyFragment(item.contentHtml()).body();
        assertThat(body.select("script")).isEmpty();
        assertThat(body.select("math").text()).contains("xy", "20");
        assertThat(body.select("img").attr("src")).isEqualTo("https://example.com/a.png");
        assertThat(body.text()).contains("a)", "Calculate the area.");
        assertThat(item.language()).isEqualTo("en-US");
        assertThat(item.originalId()).isEqualTo("id");
        assertThat(item.id()).isNotEqualTo("id");
        assertThat(registry.find(List.of("id")).getFirst()).isEqualTo(original);
        assertThat(registry.find(List.of(item.id())).getFirst()).isEqualTo(item);
        verify(client).translate(List.of("Matemática", "Calcule a área."), "pt-en");
    }

    @Test
    void failureDoesNotOverwriteOriginalOrRegisterPartialTranslation() {
        var original = new Exercise("id", "Original", "https://example.com/q", "Fonte", "Título", "1", false,
                "<p>Texto original para tradução.</p>", List.of());
        registry.remember(List.of(original));
        when(client.translate(anyList(), anyString())).thenThrow(new IllegalStateException("Unavailable"));
        assertThatThrownBy(() -> service.translate(List.of("id"), List.of())).isInstanceOf(IllegalStateException.class);
        assertThat(registry.find(List.of("id")).getFirst()).isEqualTo(original);
    }

    @Test
    void rejectsExpiredIdsBeforeCallingTranslator() {
        assertThatThrownBy(() -> service.translate(List.of("missing"), List.of()))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("410");
        verifyNoInteractions(client);
    }
}
