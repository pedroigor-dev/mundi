package br.com.mundi.search;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;

class WebSearchClientTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsRealProviderShapeAndNeverTurnsSnippetsIntoQuestions() throws Exception {
        var result = WebSearchClient.parse(mapper.readTree("""
                {"results":[{"url":"http://example.org/questions#top","title":"<b>Exercícios</b>",
                "content":"This is only an index snippet, not a question"},
                {"url":"https://example.org/questions","title":"duplicate"}]}
                """), false);
        assertThat(result.provider()).isEqualTo("Mwmbl");
        assertThat(result.hits()).containsExactly(new WebSearchClient.Hit("https://example.org/questions", "Exercícios"));
    }

    @Test
    void rejectsUnsafeSearchLinks() {
        for (String url : new String[]{"javascript:alert(1)", "file:///etc/passwd", "https://user:pass@example.com",
                "https://127.0.0.1", "https://localhost", "https://[::1]/", "https://example.com:8080/", "https://service.local"}) {
            assertThatThrownBy(() -> WebSearchClient.normalizeUrl(url)).as(url).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void parsesBraveWithoutLeakingMarkup() throws Exception {
        var result = WebSearchClient.parse(mapper.readTree("""
                {"web":{"results":[{"url":"https://example.edu/test","title":"<script>x</script>Quiz"}]}}
                """), true);
        assertThat(result.provider()).isEqualTo("Brave Search");
        assertThat(result.hits().getFirst().title()).isEqualTo("Quiz");
        assertThat(WebSearchClient.parse(mapper.readTree("{}"), true).hits()).isEmpty();
    }

    @Test
    void rejectsMalformedProviderData() throws Exception {
        assertThatThrownBy(() -> WebSearchClient.parse(mapper.readTree("{\"results\":{}}"), false)).isInstanceOf(IOException.class);
    }
}
