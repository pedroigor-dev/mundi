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
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(WebSearchClient.class);
    public record Hit(String url, String title) { }
    public record Results(List<Hit> hits, String provider, List<String> warnings) {
        public Results(List<Hit> hits, String provider) { this(hits, provider, List.of()); }
    }

    @FunctionalInterface
    interface Transport { String fetch(String url, String token) throws IOException; }

    private final ObjectMapper mapper;
    private final String braveKey;
    private final String searxngUrl;
    private final Transport transport;
    private final Cache<String, Results> cache = Caffeine.newBuilder().maximumSize(128)
            .expireAfterWrite(Duration.ofMinutes(30)).build();
    private long nextRequestAt;
    private final java.util.Map<String, Long> unavailableUntil = new java.util.HashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public WebSearchClient(ObjectMapper mapper, @Value("${MUNDI_BRAVE_SEARCH_KEY:}") String braveKey,
                           @Value("${MUNDI_SEARXNG_URL:http://127.0.0.1:8088}") String searxngUrl,
                           @Value("${MUNDI_SEARXNG_TRUSTED_HTTP_ORIGIN:}") String trustedHttpOrigin,
                           @Value("${MUNDI_SERVICE_KEY:}") String serviceKey) {
        this(mapper, braveKey, searxngUrl, trustedHttpOrigin,
                (url, token) -> fetch(url, token,
                        url.startsWith(endpoint(searxngUrl, trustedHttpOrigin) + "/search?") ? serviceKey : ""));
    }

    WebSearchClient(ObjectMapper mapper, String braveKey, String searxngUrl, Transport transport) {
        this(mapper, braveKey, searxngUrl, "", transport);
    }

    WebSearchClient(ObjectMapper mapper, String braveKey, String searxngUrl,
                    String trustedHttpOrigin, Transport transport) {
        this.mapper = mapper;
        this.braveKey = braveKey;
        this.searxngUrl = endpoint(searxngUrl, trustedHttpOrigin);
        this.transport = transport;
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
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        nextRequestAt = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        String primary = !braveKey.isBlank() ? "Brave Search" : !searxngUrl.isBlank() ? "SearXNG" : "Mwmbl";
        var warnings = new ArrayList<String>();
        for (String provider : primary.equals("Mwmbl") ? List.of(primary) : List.of(primary, "Mwmbl")) {
            if (unavailableUntil.getOrDefault(provider, 0L) > System.nanoTime()) {
                warnings.add(provider + " temporariamente indisponível; buscando em outro índice, com cobertura possivelmente menor.");
                continue;
            }
            String url = switch (provider) {
                case "Brave Search" -> "https://api.search.brave.com/res/v1/web/search?count=20&search_lang=pt-br&country=BR&q=" + encoded;
                case "SearXNG" -> searxngUrl + "/search?format=json&language=pt-BR&categories=general&q=" + encoded;
                default -> "https://api.mwmbl.org/api/v2/search/?q=" + encoded;
            };
            try {
                var root = mapper.readTree(transport.fetch(url, provider.equals("Brave Search") ? braveKey : ""));
                var parsed = provider.equals("SearXNG") ? parseSearxng(root) : parse(root, provider.equals("Brave Search"));
                if (provider.equals("SearXNG") && parsed.hits().isEmpty() && !parsed.warnings().isEmpty())
                    throw new IOException("Nenhum motor de busca respondeu com resultados.");
                warnings.addAll(parsed.warnings());
                var results = new Results(parsed.hits(), parsed.provider(), List.copyOf(warnings));
                // A transient fallback must not hide recovery of the primary provider for 30 minutes.
                if (provider.equals(primary)) cache.put(key, results);
                return results;
            } catch (IOException | RuntimeException exception) {
                LOG.warn("Search provider {} failed ({})", provider, exception.getClass().getSimpleName());
                unavailableUntil.put(provider, System.nanoTime() + Duration.ofMinutes(1).toNanos());
                warnings.add(provider + " indisponível; usando outro índice, com cobertura possivelmente menor.");
            }
        }
        throw new IOException("Nenhum provedor de busca está disponível. Tente novamente mais tarde.");
    }

    private static String fetch(String url, String token, String serviceKey) throws IOException {
        var request = Jsoup.connect(url).ignoreContentType(true).ignoreHttpErrors(true)
                .followRedirects(false).timeout(10_000).maxBodySize(1_000_000)
                .userAgent("Mundi/1.0 (educational exercise discovery)").header("Accept", "application/json");
        if (!token.isBlank()) request.header("X-Subscription-Token", token);
        if (!serviceKey.isBlank()) request.header("X-Mundi-Service-Key", serviceKey);
        var response = request.execute();
        if (response.statusCode() != 200) {
            LOG.warn("Search endpoint returned HTTP {}", response.statusCode());
            throw new IOException("Índice de busca indisponível ou com limite de consultas atingido.");
        }
        return response.body();
    }

    static String endpoint(String value) {
        return endpoint(value, "");
    }

    static String endpoint(String value, String trustedHttpOrigin) {
        if (value == null || value.isBlank()) return "";
        URI uri = URI.create(value.strip());
        boolean local = "127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()) || "[::1]".equals(uri.getHost());
        // This is operator configuration, never a host supplied through the search API.
        boolean trusted = trustedHttpOrigin != null && !trustedHttpOrigin.isBlank()
                && value.strip().replaceAll("/+$", "").equals(trustedHttpOrigin.strip().replaceAll("/+$", ""));
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !("https".equals(uri.getScheme()) || ((local || trusted) && "http".equals(uri.getScheme()))))
            throw new IllegalArgumentException("SearXNG exige HTTPS ou um endereço HTTP interno explicitamente autorizado.");
        return value.strip().replaceAll("/+$", "");
    }

    static Results parseSearxng(JsonNode root) throws IOException {
        var parsed = parse(root, false);
        List<String> warnings = root.path("unresponsive_engines").isArray()
                && !root.path("unresponsive_engines").isEmpty()
                ? List.of("Alguns motores do SearXNG não responderam; a busca pode estar incompleta.") : List.of();
        return new Results(parsed.hits(), "SearXNG", warnings);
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
                if (hits.size() == 20) break;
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
