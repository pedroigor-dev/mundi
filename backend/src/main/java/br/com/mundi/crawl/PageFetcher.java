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
    private final Cache<String, byte[]> pdfs = Caffeine.newBuilder()
            .maximumWeight(20_000_000).weigher((String key, byte[] value) -> value.length)
            .expireAfterWrite(Duration.ofMinutes(10)).build();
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
        if (response.statusCode() != 200 || !isImagePayload(response.contentType(), response.bodyAsBytes())
                || response.bodyAsBytes().length >= 1_000_000) {
            throw new IOException("Não foi possível obter a imagem completa.");
        }
        return response.bodyAsBytes();
    }

    // Some public image servers omit MIME. Accept only known raster signatures in that case;
    // the PDF asset decoder still validates dimensions, byte limits and the complete image.
    static boolean isImagePayload(String contentType, byte[] bytes) {
        String mime = contentType == null ? "" : contentType.toLowerCase(java.util.Locale.ROOT).split(";", 2)[0].strip();
        if (mime.startsWith("image/")) return true;
        if (!mime.isEmpty() && !mime.equals("application/octet-stream")) return false;
        if (bytes.length < 12) return false;
        boolean png = java.util.Arrays.equals(java.util.Arrays.copyOf(bytes, 8),
                new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        boolean jpeg = bytes[0] == (byte) 255 && bytes[1] == (byte) 216 && bytes[2] == (byte) 255;
        String header = new String(bytes, 0, 12, java.nio.charset.StandardCharsets.ISO_8859_1);
        return png || jpeg || header.startsWith("GIF87a") || header.startsWith("GIF89a")
                || header.startsWith("RIFF") && header.substring(8, 12).equals("WEBP");
    }

    public synchronized byte[] fetchPdf(URI uri) throws IOException {
        policy.verify(uri, uri.getHost());
        var rules = rulesFor(uri.getHost());
        long delay = Math.max(1000, rules.getCrawlDelay());
        if (!rules.isAllowed(uri.toString()) || delay > 5000) {
            throw new IOException("Coleta do PDF não permitida pela fonte.");
        }
        var cached = pdfs.getIfPresent(uri.toString());
        if (cached != null) return cached.clone();
        var response = request(uri, uri.getHost(), delay, 20_000_001, 20_000);
        byte[] bytes = response.bodyAsBytes();
        if (response.statusCode() != 200 || response.contentType() == null
                || !response.contentType().toLowerCase(java.util.Locale.ROOT).startsWith("application/pdf")
                || bytes.length > 20_000_000 || bytes.length < 5
                || !new String(bytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new IOException("A fonte não retornou um PDF válido de até 20 MB.");
        }
        pdfs.put(uri.toString(), bytes);
        return bytes.clone();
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
        return request(uri, host, delay, 1_000_000, 6000);
    }

    private Connection.Response request(URI uri, String host, long delay, int maxBytes, int timeout) throws IOException {
        policy.verify(uri, host);
        try {
            Thread.sleep(Math.max(0, nextRequestAt - System.currentTimeMillis()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Busca interrompida.", exception);
        }
        try {
            for (int attempt = 0; ; attempt++) {
                try {
                    return Jsoup.connect(uri.toString()).userAgent(AGENT).timeout(timeout)
                            .maxBodySize(maxBytes).followRedirects(false)
                            .ignoreHttpErrors(true).ignoreContentType(true).execute();
                } catch (javax.net.ssl.SSLHandshakeException exception) {
                    // Some public exam servers intermittently close a fresh TLS handshake.
                    // Retry once with the same certificate validation; never retry a certificate-path error.
                    if (attempt > 0 || !String.valueOf(exception.getMessage()).contains("Remote host terminated")) throw exception;
                    try { Thread.sleep(delay); }
                    catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Busca interrompida.", interrupted);
                    }
                }
            }
        } finally {
            nextRequestAt = System.currentTimeMillis() + delay;
        }
    }
}
