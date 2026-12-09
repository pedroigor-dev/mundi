package br.com.mundi.pdf;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.search.SearchResult.Exercise;
import br.com.mundi.source.SourceCatalog;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

@Component
public class ExamAssets {
    private final PageFetcher fetcher;
    private final SourceCatalog catalog;
    private final Cache<String, Raster> images = Caffeine.newBuilder()
            .maximumWeight(16_000_000).weigher((String key, Raster value) -> value.dataUri().length() * 2)
            .expireAfterWrite(Duration.ofMinutes(30)).build();

    public ExamAssets(PageFetcher fetcher, SourceCatalog catalog) {
        this.fetcher = fetcher;
        this.catalog = catalog;
    }

    public String embed(Exercise exercise, long deadline) throws IOException {
        if (!exercise.mediaIssues().isEmpty()) {
            throw new IOException("Há uma imagem não preservada nesta questão.");
        }
        var body = Jsoup.parseBodyFragment(exercise.contentHtml()).body();
        if (body.select("img").size() > 80) {
            throw new IOException("A questão contém imagens demais para exportação.");
        }
        for (var image : body.select("img")) {
            if (System.nanoTime() > deadline) {
                throw new IOException("O carregamento das imagens excedeu o tempo disponível.");
            }
            String uri = image.attr("src");
            var raster = images.getIfPresent(uri);
            if (raster == null) {
                byte[] bytes;
                if (uri.startsWith("data:image/png;base64,") || uri.startsWith("data:image/jpeg;base64,")) {
                    try {
                        bytes = Base64.getDecoder().decode(uri.substring(uri.indexOf(',') + 1));
                    } catch (IllegalArgumentException exception) {
                        throw new IOException("Imagem incorporada inválida.", exception);
                    }
                } else {
                    var target = URI.create(uri);
                    var pageHost = URI.create(exercise.sourceUrl()).getHost();
                    boolean allowed = pageHost.equals(target.getHost()) || catalog.all().stream().anyMatch(source -> source.host().equals(pageHost)
                            && (source.host().equals(target.getHost()) || source.mediaHosts().contains(target.getHost())));
                    if (!allowed) {
                        throw new IOException("Origem da imagem não autorizada.");
                    }
                    bytes = fetcher.fetchImage(target, target.getHost());
                }
                raster = normalize(bytes);
                images.put(uri, raster);
            }
            image.attr("src", raster.dataUri());
            double maxHeight = exercise.extractorVersion().startsWith("pdf-crop-") ? 650.0 : 180.0;
            double scale = Math.min(1, Math.min(540.0 / raster.width(), maxHeight / raster.height()));
            image.attr("width", String.valueOf(Math.max(1, Math.round(raster.width() * scale))));
            image.attr("height", String.valueOf(Math.max(1, Math.round(raster.height() * scale))));
        }
        // MathML/SVG are already sanitized at extraction. Restore XML attribute casing for the PDF renderer.
        for (Element svg : body.select("svg")) {
            svg.attr("xmlns", "http://www.w3.org/2000/svg");
            if (svg.hasAttr("viewbox")) {
                String viewBox = svg.attr("viewbox");
                svg.removeAttr("viewbox");
                svg.attr("viewBox", viewBox);
            }
        }
        body.select("math").attr("xmlns", "http://www.w3.org/1998/Math/MathML");
        return body.html();
    }

    static Raster normalize(byte[] bytes) throws IOException {
        if (bytes.length > 1_000_000) {
            throw new IOException("Imagem excede o tamanho permitido.");
        }
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new IOException("Formato de imagem não suportado.");
            }
            var reader = readers.next();
            try {
                reader.setInput(stream);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > 12_000_000) {
                    throw new IOException("Dimensões de imagem excedem o limite.");
                }
                var image = reader.read(0);
                var output = new ByteArrayOutputStream();
                ImageIO.write(image, "png", output);
                if (output.size() > 4_000_000) {
                    throw new IOException("Imagem decodificada excede o limite.");
                }
                return new Raster("data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray()), width, height);
            } finally {
                reader.dispose();
            }
        }
    }

    record Raster(String dataUri, int width, int height) {
    }
}
