package br.com.mundi.pdf;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.source.SourceCatalog;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamAssetsTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "UklGRjwAAABXRUJQVlA4IDAAAADQAQCdASoQAAwAAUAmJaACdLoB+AADsAD+8ut//NgVzXPv9//S4P0uD9Lg/9KQAAA=",
            "UklGRhwAAABXRUJQVlA4TA8AAAAvD8ACAAcQ/Y/+ByKi/wEA"})
    void convertsAuthorialLossyAndLosslessWebpFixturesWithoutLosingPixels(String encoded) throws Exception {
        var raster = ExamAssets.normalize(java.util.Base64.getDecoder().decode(encoded));
        assertThat(raster.width()).isEqualTo(16);
        assertThat(raster.height()).isEqualTo(12);
        var png = java.util.Base64.getDecoder().decode(raster.dataUri().split(",", 2)[1]);
        var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        var color = new java.awt.Color(image.getRGB(4, 4));
        assertThat(color.getRed()).isGreaterThan(240);
        assertThat(color.getBlue()).isLessThan(15);
    }
    private final PageFetcher fetcher = mock(PageFetcher.class);
    private final SourceCatalog catalog = mock(SourceCatalog.class);
    private final ExamAssets assets = new ExamAssets(fetcher, catalog);

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"pdf-crop-v1,600", "pdf-crop-v2,600", "generic-pt-v1,180"})
    void preservesReadableSizeAcrossPdfExtractorVersions(String version, int expectedHeight) throws Exception {
        var image = new java.awt.image.BufferedImage(400, 600, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", bytes);
        var src = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        var item = new br.com.mundi.search.SearchResult.Exercise("crop", "Calcule a expressao.",
                "https://example.org/list.pdf", "Example", "List", version, true, "<img src='" + src + "'>", List.of());
        var embedded = org.jsoup.Jsoup.parse(assets.embed(item, Long.MAX_VALUE)).selectFirst("img");
        assertThat(embedded.attr("height")).isEqualTo(Integer.toString(expectedHeight));
        verifyNoInteractions(fetcher);
    }

    @Test
    void embedsSameHostImageFromDynamicallyDiscoveredSource() throws Exception {
        when(catalog.all()).thenReturn(List.of());
        var image = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", bytes);
        when(fetcher.fetchImage(java.net.URI.create("https://new-source.example/figure.png"), "new-source.example"))
                .thenReturn(bytes.toByteArray());
        var item = new br.com.mundi.search.SearchResult.Exercise("dynamic", "Explique a figura.",
                "https://new-source.example/questions", "New source", "Questions", "generic-pt-v1", true,
                "<img src='https://new-source.example/figure.png'>", List.of());
        assertThat(assets.embed(item, Long.MAX_VALUE)).contains("data:image/png;base64,");
        verify(fetcher).fetchImage(java.net.URI.create("https://new-source.example/figure.png"), "new-source.example");
    }

    @ParameterizedTest
    @ValueSource(strings = {"data:image/png;base64,%%%", "data:image/png;base64,", "data:image/png;base64,YWJjZA=="})
    void refusesMalformedBase64AndNonImageContent(String src) {
        var item = ExamPdfTest.exercise("sample", "<img src='" + src + "'>");
        assertThatThrownBy(() -> assets.embed(item, Long.MAX_VALUE)).isInstanceOf(IOException.class);
        verifyNoInteractions(fetcher);
    }

    @Test
    void doesNotDownloadUnconfiguredMediaHosts() {
        when(catalog.all()).thenReturn(List.of());
        var item = ExamPdfTest.exercise("sample", "<img src='https://evil.org/a.png'>");
        assertThatThrownBy(() -> assets.embed(item, Long.MAX_VALUE))
                .isInstanceOf(IOException.class).hasMessageContaining("não autorizada");
        verifyNoInteractions(fetcher);
    }

    @Test
    void stopsWhenDeadlineOrImageCountLimitIsExceeded() {
        var item = ExamPdfTest.exercise("sample", "<img src='https://example.com/a.png'>");
        assertThatThrownBy(() -> assets.embed(item, 0)).isInstanceOf(IOException.class).hasMessageContaining("tempo");
        var many = ExamPdfTest.exercise("sample", "<img src='https://example.com/a.png'>".repeat(81));
        assertThatThrownBy(() -> assets.embed(many, Long.MAX_VALUE)).isInstanceOf(IOException.class).hasMessageContaining("demais");
        verifyNoInteractions(fetcher);
    }

    @Test
    void rejectsOversizedEncodedImageBeforeDecoding() {
        assertThatThrownBy(() -> ExamAssets.normalize(new byte[1_000_001]))
                .isInstanceOf(IOException.class).hasMessageContaining("tamanho");
    }
}
