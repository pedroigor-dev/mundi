package br.com.mundi.crawl;

import br.com.mundi.source.Source;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import crawlercommons.robots.BaseRobotRules;
import crawlercommons.robots.SimpleRobotRulesParser;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

@Component
public class PageFetcher {
    private static final String AGENT = "MundiBot/1.0 (educational exercise search)";
    private final UrlPolicy policy;
    private final Cache<String, BaseRobotRules> robots = Caffeine.newBuilder()
            .maximumSize(50).expireAfterWrite(Duration.ofHours(1)).build();
    private final Cache<String, Document> pages = Caffeine.newBuilder()
            .maximumSize(50).expireAfterWrite(Duration.ofMinutes(10)).build();
    private long nextRequestAt;

    public PageFetcher(UrlPolicy policy) {
        this.policy = policy;
    }

    // One outbound request at a time; shared by all searches, including robots.txt.
    public synchronized Document fetch(URI uri, Source source) throws IOException {
        policy.verify(uri, source.host());
        var rules = rulesFor(source.host());
        if (!rules.isAllowed(uri.toString())) {
            throw new IOException("Coleta não permitida pelo robots.txt.");
        }
        var cached = pages.getIfPresent(uri.toString());
        if (cached != null) {
            return cached.clone();
        }
        long delay = Math.max(1000, rules.getCrawlDelay());
        if (delay > 5000) {
            throw new IOException("Fonte exige intervalo incompatível com busca interativa.");
        }
        var response = request(uri, source.host(), delay);
        if (response.statusCode() != 200 || response.contentType() == null
                || !response.contentType().toLowerCase(java.util.Locale.ROOT).startsWith("text/html")
                || response.bodyAsBytes().length >= 1_000_000) {
            throw new IOException("Fonte indisponível ou conteúdo não HTML (HTTP " + response.statusCode() + ").");
        }
        var document = response.parse();
        pages.put(uri.toString(), document);
        return document.clone();
    }

    public synchronized byte[] fetchImage(URI uri, String host) throws IOException {
        policy.verify(uri, host);
        var rules = rulesFor(host);
        long delay = Math.max(1000, rules.getCrawlDelay());
        if (!rules.isAllowed(uri.toString()) || delay > 5000) {
            throw new IOException("Coleta da imagem não permitida pela fonte.");
        }
        var response = request(uri, host, delay);
        if (response.statusCode() != 200 || response.contentType() == null
                || !response.contentType().toLowerCase().startsWith("image/")
                || response.bodyAsBytes().length >= 1_000_000) {
            throw new IOException("Não foi possível obter a imagem completa.");
        }
        return response.bodyAsBytes();
    }

    private BaseRobotRules rulesFor(String host) throws IOException {
        var cached = robots.getIfPresent(host);
        if (cached != null) {
            return cached;
        }
        URI uri = URI.create("https://" + host + "/robots.txt");
        var response = request(uri, host, 1000);
        // RFC 9309 §2.3.1.3: an absent robots file is not a disallow rule.
        // Explicit blocks (401/403/429), redirects, invalid content and server/network failures still fail closed.
        if (response.statusCode() == 404 || response.statusCode() == 410) {
            var rules = new crawlercommons.robots.SimpleRobotRules(
                    crawlercommons.robots.SimpleRobotRules.RobotRulesMode.ALLOW_ALL);
            robots.put(host, rules);
            return rules;
        }
        if (response.statusCode() != 200 || response.contentType() == null
                || !response.contentType().toLowerCase(java.util.Locale.ROOT).startsWith("text/plain")
                || response.bodyAsBytes().length >= 1_000_000) {
            throw new IOException("Não foi possível verificar o robots.txt da fonte.");
        }
        var rules = parseRobots(uri.toString(), response.bodyAsBytes(), response.contentType());
        robots.put(host, rules);
        return rules;
    }

    static BaseRobotRules parseRobots(String url, byte[] body, String contentType) {
        return new SimpleRobotRulesParser().parseContent(url, body, contentType, List.of("mundibot"));
    }

    private Connection.Response request(URI uri, String host, long delay) throws IOException {
        policy.verify(uri, host);
        try {
            Thread.sleep(Math.max(0, nextRequestAt - System.currentTimeMillis()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Busca interrompida.", exception);
        }
        try {
            return Jsoup.connect(uri.toString()).userAgent(AGENT).timeout(6000)
                    .maxBodySize(1_000_000).followRedirects(false)
                    .ignoreHttpErrors(true).ignoreContentType(true).execute();
        } finally {
            nextRequestAt = System.currentTimeMillis() + delay;
        }
    }
}
