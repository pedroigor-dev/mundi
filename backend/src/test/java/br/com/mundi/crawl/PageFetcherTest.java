package br.com.mundi.crawl;

import br.com.mundi.source.Source;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PageFetcherTest {
    @Test void recognizesMissingMimeOnlyForKnownRasterSignatures() {
        byte[] webp = java.util.Base64.getDecoder().decode("UklGRhwAAABXRUJQVlA4TA8AAAAvD8ACAAcQ/Y/+ByKi/wEA");
        assertThat(PageFetcher.isImagePayload(null, webp)).isTrue();
        assertThat(PageFetcher.isImagePayload("application/octet-stream", webp)).isTrue();
        assertThat(PageFetcher.isImagePayload("text/html", webp)).isFalse();
        assertThat(PageFetcher.isImagePayload(null, "<html>Not an image</html>".getBytes(StandardCharsets.UTF_8))).isFalse();
        assertThat(PageFetcher.isImagePayload(null, new byte[2])).isFalse();
    }
    private final Source source = new Source("Test", "example.com", "https://example.com/index", "Math",
            "article", "h2", "script", "3", null, null, List.of());
    private final URI target = URI.create("https://example.com/exercises");

    private Connection.Response response(int status, String type, byte[] body) {
        var response = mock(Connection.Response.class);
        when(response.statusCode()).thenReturn(status);
        when(response.contentType()).thenReturn(type);
        when(response.bodyAsBytes()).thenReturn(body);
        return response;
    }

    private Connection.Response robots() {
        return response(200, "text/plain", "User-agent: *\nAllow: /".getBytes(StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @CsvSource({"302,text/plain", "401,text/plain", "403,text/plain", "429,text/plain", "500,text/plain", "200,text/html", "200,application/json"})
    void refusesUnavailableOrHtmlRobots(int status, String type) throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var rules = response(status, type, new byte[0]);
            when(connection.execute()).thenReturn(rules);
            assertThatThrownBy(() -> new PageFetcher(mock(UrlPolicy.class)).fetch(target, source))
                    .isInstanceOf(IOException.class).hasMessageContaining("robots");
            verify(connection, times(1)).execute();
        }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {404, 410})
    void absentRobotsAllowsPublicHtmlAndCachesTheAbsence(int status) throws Exception {
        var document = Jsoup.parse("<article><p>Public exercise</p></article>");
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var page = response(200, "text/html", new byte[100]);
            when(page.parse()).thenReturn(document);
            var absent = response(status, "text/html", new byte[0]);
            when(connection.execute()).thenReturn(absent, page);
            var fetcher = new PageFetcher(mock(UrlPolicy.class));
            assertThat(fetcher.fetch(target, source).text()).contains("Public exercise");
            assertThat(fetcher.fetch(target, source).text()).contains("Public exercise");
            verify(connection, times(2)).execute();
        }
    }

    @ParameterizedTest
    @CsvSource({"302,text/html,0", "403,text/html,0", "500,text/html,0", "200,application/json,0", "200,text/html,1000000"})
    void rejectsRedirectsServerErrorsWrongTypeAndTruncatedHtml(int status, String type, int size) throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var page = response(status, type, new byte[size]);
            var rules = robots();
            when(connection.execute()).thenReturn(rules, page);
            assertThatThrownBy(() -> new PageFetcher(mock(UrlPolicy.class)).fetch(target, source))
                    .isInstanceOf(IOException.class);
            verify(page, never()).parse();
        }
    }

    @Test
    void cachedDocumentsAreClonedSoExtractionCannotPoisonFutureSearches() throws Exception {
        var document = Jsoup.parse("<article><p>Original content</p></article>");
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var page = response(200, "text/html; charset=utf-8", new byte[100]);
            when(page.parse()).thenReturn(document);
            var rules = robots();
            when(connection.execute()).thenReturn(rules, page);
            var fetcher = new PageFetcher(mock(UrlPolicy.class));
            fetcher.fetch(target, source).select("p").remove();
            assertThat(fetcher.fetch(target, source).text()).isEqualTo("Original content");
            verify(connection, times(2)).execute();
        }
    }

    @Test
    void blockedRobotsNeverFetchesThePage() throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var rules = response(200, "text/plain", "User-agent: *\nDisallow: /".getBytes(StandardCharsets.UTF_8));
            when(connection.execute()).thenReturn(rules);
            assertThatThrownBy(() -> new PageFetcher(mock(UrlPolicy.class)).fetch(target, source))
                    .isInstanceOf(IOException.class).hasMessageContaining("não permitida");
            verify(connection, times(1)).execute();
        }
    }

    @ParameterizedTest
    @CsvSource({"200,application/pdf,valid,true", "200,text/html,valid,false", "302,application/pdf,valid,false", "200,application/pdf,invalid,false", "200,application/pdf,large,false"})
    void validatesPdfTypeSignatureSizeAndRejectsRedirects(int status, String type, String content, boolean allowed) throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            byte[] bytes = content.equals("large") ? new byte[20_000_001]
                    : (content.equals("valid") ? "%PDF-1.7 test" : "HTML").getBytes(StandardCharsets.US_ASCII);
            var page = response(status, type, bytes);
            var rules = robots();
            when(connection.execute()).thenReturn(rules, page);
            var fetcher = new PageFetcher(mock(UrlPolicy.class));
            if (allowed) assertThat(fetcher.fetchPdf(target)).isEqualTo(bytes);
            else assertThatThrownBy(() -> fetcher.fetchPdf(target)).isInstanceOf(IOException.class);
            verify(connection).maxBodySize(20_000_001);
        }
    }

    @Test void pdfAlsoHonorsRobotsBlocks() throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var rules = response(200, "text/plain", "User-agent: *\nDisallow: /".getBytes(StandardCharsets.UTF_8));
            when(connection.execute()).thenReturn(rules);
            assertThatThrownBy(() -> new PageFetcher(mock(UrlPolicy.class)).fetchPdf(target)).isInstanceOf(IOException.class);
            verify(connection, times(1)).execute();
        }
    }

    @Test void retriesOneTerminatedHandshakeButKeepsCertificateValidation() throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var rules = robots();
            var pdf = response(200, "application/pdf", "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII));
            when(connection.execute()).thenReturn(rules)
                    .thenThrow(new javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake")).thenReturn(pdf);
            assertThat(new PageFetcher(mock(UrlPolicy.class)).fetchPdf(target)).isNotEmpty();
            verify(connection, times(3)).execute();
        }
    }

    @Test void certificatePathErrorsAreNotRetried() throws Exception {
        try (var jsoup = mockStatic(Jsoup.class)) {
            var connection = mock(Connection.class, RETURNS_SELF);
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            when(connection.execute()).thenThrow(new javax.net.ssl.SSLHandshakeException("PKIX path building failed"));
            assertThatThrownBy(() -> new PageFetcher(mock(UrlPolicy.class)).fetchPdf(target)).isInstanceOf(IOException.class);
            verify(connection, times(1)).execute();
        }
    }
}
