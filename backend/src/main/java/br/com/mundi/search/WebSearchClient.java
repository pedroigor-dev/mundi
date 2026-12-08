package br.com.mundi.search;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Search APIs discover URLs; their snippets are never used as exercise content. */
@Component
public class WebSearchClient {
    public record Hit(String url, String title) { }
    public record Results(List<Hit> hits, String provider) { }

    private final ObjectMapper mapper;
    private final String braveKey;
    private final Cache<String, Results> cache = Caffeine.newBuilder().maximumSize(128)
            .expireAfterWrite(Duration.ofMinutes(30)).build();
    private long nextRequestAt;

    public WebSearchClient(ObjectMapper mapper, @Value("${MUNDI_BRAVE_SEARCH_KEY:}") String braveKey) {
        this.mapper = mapper;
        this.braveKey = braveKey;
    }

    public synchronized Results search(String query) throws IOException {
        String key = query.trim().toLowerCase(java.util.Locale.ROOT);
        Results cached = cache.getIfPresent(key);
        if (cached != null) return cached;
        long remaining = nextRequestAt - System.nanoTime();
        if (remaining > Duration.ofSeconds(2).toNanos()) {
            throw new IOException("O índice de busca está em intervalo entre consultas. Tente novamente em instantes.");
        }
        if (remaining > 0) {
            try { Thread.sleep(Duration.ofNanos(remaining)); }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IOException("Busca interrompida.");
            }
        }
        boolean brave = !braveKey.isBlank();
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String url = brave
                ? "https://api.search.brave.com/res/v1/web/search?count=8&search_lang=pt-br&country=BR&q=" + encoded
                : "https://api.mwmbl.org/api/v2/search/?q=" + encoded;
        nextRequestAt = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        var request = Jsoup.connect(url).ignoreContentType(true).ignoreHttpErrors(true)
                .followRedirects(false).timeout(8_000).maxBodySize(500_000)
                .userAgent("Mundi/1.0 (educational exercise discovery)").header("Accept", "application/json");
        if (brave) request.header("X-Subscription-Token", braveKey);
        var response = request.execute();
        if (response.statusCode() != 200) {
            nextRequestAt = System.nanoTime() + Duration.ofMinutes(1).toNanos();
            throw new IOException("Índice de busca indisponível ou com limite de consultas atingido.");
        }
        try {
            var results = parse(mapper.readTree(response.body()), brave);
            cache.put(key, results);
            return results;
        } catch (RuntimeException exception) {
            throw new IOException("O índice de busca retornou dados inválidos.");
        }
    }

    static Results parse(JsonNode root, boolean brave) throws IOException {
        var nodes = brave ? root.path("web").path("results") : root.path("results");
        // Brave omits web when there are no results.
        if (nodes.isMissingNode() && brave) return new Results(List.of(), "Brave Search");
        if (!nodes.isArray()) throw new IOException("Resposta inválida do índice de busca.");
        var hits = new ArrayList<Hit>();
        for (var node : nodes) {
            try {
                URI uri = normalizeUrl(node.path("url").asString());
                String title = Jsoup.parse(node.path("title").asString()).text();
                if (!title.isBlank() && hits.stream().noneMatch(hit -> hit.url().equals(uri.toString()))) {
                    hits.add(new Hit(uri.toString(), title.substring(0, Math.min(title.length(), 240))));
                }
                if (hits.size() == 8) break;
            } catch (IllegalArgumentException ignored) {
                // Unsafe or malformed results are not links or crawl candidates.
            }
        }
        return new Results(List.copyOf(hits), brave ? "Brave Search" : "Mwmbl");
    }

    public static URI normalizeUrl(String value) {
        if (value == null || value.length() > 2048) throw new IllegalArgumentException("Invalid URL");
        URI uri = URI.create(value);
        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || !uri.getHost().contains(".") || uri.getHost().matches("[0-9.]+")
                || uri.getHost().contains(":") || uri.getHost().endsWith(".local")) {
            throw new IllegalArgumentException("Unsafe URL");
        }
        // Upgrade old index links to HTTPS, never fall back to unencrypted crawling.
        return URI.create("https://" + uri.getRawAuthority() +
                (uri.getRawPath().isBlank() ? "/" : uri.getRawPath()) +
                (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()));
    }
}
