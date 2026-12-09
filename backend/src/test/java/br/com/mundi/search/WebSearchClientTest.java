package br.com.mundi.search;

import java.io.IOException;
import java.util.List;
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

    @Test void parsesSearxngPartialResultsAndDiscardsInvalidLinks() throws Exception {
        var result = WebSearchClient.parseSearxng(mapper.readTree("""
                {"results":[{"url":"http:///go/invalid","title":"Bad"},
                {"url":"https://example.org/questions","title":"<b>List</b>","content":"Not an exercise"}],
                "unresponsive_engines":[["engine","access denied"]]}
                """));
        assertThat(result.provider()).isEqualTo("SearXNG");
        assertThat(result.hits()).containsExactly(new WebSearchClient.Hit("https://example.org/questions", "List"));
        assertThat(result.warnings()).hasSize(1);
    }

    @Test void usesLocalSearchAndCachesWithoutCallingPaidProvider() throws Exception {
        var calls = new java.util.ArrayList<String>();
        var client = new WebSearchClient(mapper, "", "http://127.0.0.1:8088/", (url, token) -> {
            calls.add(url);
            assertThat(token).isEmpty();
            return "{\"results\":[{\"url\":\"https://example.org/test\",\"title\":\"Quiz\"}]}";
        });
        assertThat(client.search("exercícios enfermagem").provider()).isEqualTo("SearXNG");
        client.search("exercícios enfermagem");
        assertThat(calls).hasSize(1);
        assertThat(calls.getFirst()).startsWith("http://127.0.0.1:8088/search?format=json").contains("exerc%C3%ADcios");
    }

    @Test void fallsBackAfterLocalFailureAndDoesNotLeakToken() throws Exception {
        var client = new WebSearchClient(mapper, "", "http://127.0.0.1:8088", (url, token) -> {
            assertThat(token).isEmpty();
            if (url.contains("127.0.0.1")) throw new IOException("offline");
            assertThat(url).startsWith("https://api.mwmbl.org/");
            return "{\"results\":[]}";
        });
        var result = client.search("test");
        assertThat(result.provider()).isEqualTo("Mwmbl");
        assertThat(result.warnings()).anyMatch(w -> w.contains("SearXNG indisponível"));
    }

    @Test void failsClearlyWhenAllProvidersFail() {
        var client = new WebSearchClient(mapper, "", "http://127.0.0.1:8088", (url, token) -> { throw new IOException("offline"); });
        assertThatThrownBy(() -> client.search("test")).isInstanceOf(IOException.class).hasMessageContaining("Nenhum provedor");
    }

    @Test void fullyFailedSearxngUsesFallbackButValidEmptyResultDoesNot() throws Exception {
        var calls = new java.util.ArrayList<String>();
        var client = new WebSearchClient(mapper, "", "http://127.0.0.1:8088", (url, token) -> {
            calls.add(url);
            return url.contains("127.0.0.1") ? "{\"results\":[],\"unresponsive_engines\":[[\"engine\",\"timeout\"]]}" : "{\"results\":[]}";
        });
        assertThat(client.search("test").provider()).isEqualTo("Mwmbl");
        assertThat(calls).hasSize(2);
        var empty = new WebSearchClient(mapper, "", "http://127.0.0.1:8088", (url, token) -> {
            assertThat(url).contains("127.0.0.1");
            return "{\"results\":[]}";
        });
        assertThat(empty.search("unknown").provider()).isEqualTo("SearXNG");
    }

    @Test void validatesOperatorConfiguredEndpoint() {
        assertThat(WebSearchClient.endpoint("http://localhost:8088/")).isEqualTo("http://localhost:8088");
        assertThat(WebSearchClient.endpoint("https://search.example.org/")).isEqualTo("https://search.example.org");
        for (String value : List.of("http://remote.example.org", "file:///etc/passwd", "https://u:p@example.org", "https://example.org/?q=test"))
            assertThatThrownBy(() -> WebSearchClient.endpoint(value)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void permitsOnlyTheExactOperatorConfiguredInternalHttpEndpoint() throws Exception {
        assertThat(WebSearchClient.endpoint("http://search:8080/", "http://search:8080"))
                .isEqualTo("http://search:8080");
        for (String value : List.of("http://other:8080", "http://search:9090", "http://search:8080.evil.org")) {
            assertThatThrownBy(() -> WebSearchClient.endpoint(value, "http://search:8080"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> WebSearchClient.endpoint("http://u:p@search:8080", "http://u:p@search:8080"))
                .isInstanceOf(IllegalArgumentException.class);
        var client = new WebSearchClient(mapper, "", "http://search:8080", "http://search:8080", (url, token) -> {
            assertThat(url).startsWith("http://search:8080/search?");
            return "{\"results\":[]}";
        });
        assertThat(client.search("test").provider()).isEqualTo("SearXNG");
    }
}
