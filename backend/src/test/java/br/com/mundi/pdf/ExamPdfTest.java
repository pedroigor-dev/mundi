package br.com.mundi.pdf;

import br.com.mundi.search.SearchResult.Exercise;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExamPdfTest {
    @Test void longWritingProposalStartsOnFirstPageAndKeepsSupportingTexts() throws Exception {
        String html = "<p>Redija um texto sobre o tema inclusão digital.</p>"
                + ("<p>Texto de apoio autoral: " + "A comunidade debate acesso, educação e participação. ".repeat(12) + "</p>").repeat(5);
        var essay = new Exercise("essay", "Redija", "https://example.org/proposta", "Example", "Proposta autoral",
                "essay-v1", false, html, List.of());
        var pdf = new ExamPdfRenderer().render(new ExamRequest("Redação", "Inclusão digital", List.of("essay")),
                List.of(new ExamPdfRenderer.Question(essay, html)));
        try (var document = Loader.loadPDF(pdf)) {
            var reader = new PDFTextStripper(); reader.setEndPage(1);
            assertThat(reader.getText(document)).contains("PROPOSTA 01", "Redija um texto");
            assertThat(new PDFTextStripper().getText(document)).contains("Texto de apoio autoral", "Referências");
        }
    }
    @Test
    void rendersEnglishLabelsAndTranslationNotice() throws Exception {
        String html = "<p>Which planet is closest to the Sun?</p><p>A) Mercury B) Mars</p>";
        var pdf = new ExamPdfRenderer().render(new ExamRequest("Science", "Solar system", List.of("sample"), "en-US"),
                List.of(new ExamPdfRenderer.Question(exercise("sample", html), html)));
        try (var document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Practice booklet", "QUESTION 01", "Question references", "NAME", "PAGE",
                    "Automatically translated", "Which planet").doesNotContain("Caderno", "QUESTÃO", "NOME", "PÁGINA");
        }
    }

    static Exercise exercise(String id, String html) {
        return new Exercise(id, "Questão autoral de teste", "https://example.com/exercise", "Fonte de teste",
                "Exercícios autorais", "3", true, html, List.of());
    }

    @Test
    void embedsImagesAndRendersMathWithA4PagesAndReferences() throws Exception {
        var image = new BufferedImage(240, 80, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 240, 80);
        graphics.setColor(new Color(23, 55, 43));
        graphics.fillRect(20, 10, 100, 60);
        graphics.dispose();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        var raster = ExamAssets.normalize(bytes.toByteArray());
        var html = "<p>Observe o retângulo e calcule a área. Considere x<sup>2</sup> = 16.</p>"
                + "<img class='illustration' width='240' height='80' src='" + raster.dataUri() + "'/>"
                + "<p>A) 16 cm<sup>2</sup><br/>B) 32 cm<sup>2</sup><br/>C) 64 cm<sup>2</sup></p>"
                + "<p>Fração: <math xmlns='http://www.w3.org/1998/Math/MathML'><mfrac><mn>1</mn><mn>2</mn></mfrac></math></p>"
                + "<svg xmlns='http://www.w3.org/2000/svg' width='100' height='30'><rect x='0' y='0' width='60' height='20' fill='#17372b'/></svg>";
        var question = exercise("sample", html);
        var pdf = new ExamPdfRenderer().render(new ExamRequest("Matemática", "Frações e áreas", List.of("sample")),
                List.of(new ExamPdfRenderer.Question(question, html)));
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isGreaterThanOrEqualTo(2);
            assertThat(document.getPage(0).getMediaBox().getWidth()).isBetween(594f, 597f);
            assertThat(document.getPage(0).getMediaBox().getHeight()).isBetween(840f, 844f);
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Caderno de questões", "QUESTÃO 01", "Referências", "NOME", "PÁGINA");
            assertThat(document.getPage(0).getResources().getXObjectNames().iterator().hasNext()).isTrue();
        }
        Files.createDirectories(Path.of("target/pdf-review"));
        Files.write(Path.of("target/pdf-review/fixture.pdf"), pdf);
    }

    @Test
    void preservesInlineRasterFormulasInsideTextAndAlternatives() throws Exception {
        var image = new BufferedImage(18, 30, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 18, 30);
        graphics.setColor(Color.BLACK);
        graphics.drawString("1", 4, 10);
        graphics.drawLine(2, 14, 15, 14);
        graphics.drawString("2", 4, 28);
        graphics.dispose();
        var stream = new ByteArrayOutputStream();
        ImageIO.write(image, "png", stream);
        var raster = ExamAssets.normalize(stream.toByteArray());
        var html = "<p>Calcule <img class='formula' width='18' height='30' src='" + raster.dataUri() + "'/> de vinte.</p>";
        var pdf = new ExamPdfRenderer().render(new ExamRequest("Matemática", "Frações", List.of("formula")),
                List.of(new ExamPdfRenderer.Question(exercise("formula", html), html)));
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getPage(0).getResources().getXObjectNames().iterator().hasNext()).isTrue();
        }
    }

    @Test
    void rejectsInvalidImagesAndExpiredExerciseIds() {
        assertThatThrownBy(() -> ExamAssets.normalize("<script>no image</script>".getBytes()))
                .isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> new ExerciseRegistry().find(List.of("unknown")))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("410");
    }

    @Test
    void registryPreservesSelectedOrderAndSubset() {
        var registry = new ExerciseRegistry();
        registry.remember(List.of(exercise("a", "<p>A</p>"), exercise("b", "<p>B</p>")));
        assertThat(registry.find(List.of("b", "a"))).extracting(Exercise::id).containsExactly("b", "a");
        assertThat(registry.find(List.of("b"))).hasSize(1);
    }
}
