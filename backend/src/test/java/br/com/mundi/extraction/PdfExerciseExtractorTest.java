package br.com.mundi.extraction;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PdfExerciseExtractorTest {
    @org.junit.jupiter.api.Test void mixedTopicHeadingDoesNotIncludeUnrelatedQuestions() throws Exception {
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            try (var stream = new PDPageContentStream(doc, doc.getPage(0))) {
                text(stream, 35, 725, "Lista de exercicios: demanda/oferta - receita/custo");
                text(stream, 35, 680, "1. Calcule o equilibrio entre a oferta e a demanda neste mercado.");
                text(stream, 35, 600, "2. Determine o custo total para a producao de quarenta unidades.");
            }
            var bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "oferta e demanda", 1, deadline());
            assertThat(result.items()).hasSize(1);
            assertThat(result.items().getFirst().prompt()).contains("equilibrio");
        }
    }
    @org.junit.jupiter.api.Test void omitsInlineSolutionsAndQuestionsDependingOnMissingExercises() throws Exception {
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            try (var stream = new PDPageContentStream(doc, doc.getPage(0))) {
                text(stream, 35, 710, "1. Calcule a probabilidade de dois sucessos em cinco tentativas.");
                text(stream, 35, 670, "Solucao");
                text(stream, 35, 650, "A resposta final e 0.25.");
                text(stream, 35, 590, "2. Determine a media dos valores obtidos no exercicio 1.");
            }
            var bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "", 1, deadline());
            assertThat(result.items()).hasSize(1);
            assertThat(result.items().getFirst().prompt()).doesNotContain("Solucao", "0.25");
            assertThat(result.warnings()).anyMatch(w -> w.contains("dependem"));
        }
    }
    @org.junit.jupiter.api.Test void listHeadingCanSupplyTopicButUnrelatedTopicsStayExcluded() throws Exception {
        try (var doc = new PDDocument()) {
            var page = new PDPage();
            doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                text(stream, 35, 725, "Lista de exercicios: distribuicao binomial");
                text(stream, 35, 680, "1. Calcule a probabilidade de dois sucessos em cinco tentativas.");
                text(stream, 35, 600, "2. Determine a probabilidade de tres sucessos em oito tentativas.");
            }
            var bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            assertThat(extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "distribuicao binomial", 1, deadline()).items()).hasSize(2);
            assertThat(extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "geometria analitica", 1, deadline()).items()).isEmpty();
        }
    }
    private final PdfExerciseExtractor extractor = new PdfExerciseExtractor();
    private long deadline() { return System.nanoTime() + Duration.ofSeconds(30).toNanos(); }

    @Test void extractsOpenUniversityProblemsAndStopsBeforeAnswers() throws Exception {
        try (var doc = new PDDocument()) {
            var page = new PDPage();
            doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                text(stream, 35, 720, "Lista de exercicios de algebra e calculo");
                text(stream, 35, 690, "1. Determine o dominio da funcao f(x,y) = x² + y².");
                text(stream, 35, 670, "a) Represente a regiao no plano cartesiano.");
                text(stream, 35, 590, "2. Calcule o produto das matrizes A e B dadas abaixo.");
                text(stream, 35, 570, "A = [1,2] e B = [3,4].");
                text(stream, 35, 470, "Respostas:");
                text(stream, 35, 450, "1. Determine com a resposta secreta que deve ficar fora.");
            }
            var bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "Lista", "", 1, deadline());
            assertThat(result.items()).hasSize(2);
            assertThat(result.items().getFirst().prompt()).contains("dominio").doesNotContain("matrizes");
            assertThat(result.items().get(1).prompt()).contains("A = [1,2]").doesNotContain("Respostas", "secreta");
        }
    }

    static void text(PDPageContentStream stream, float x, float y, String value) throws IOException {
        stream.beginText(); stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
        stream.newLineAtOffset(x, y); stream.showText(value); stream.endText();
    }

    static void question(PDPageContentStream stream, float x, float y, int number) throws IOException {
        text(stream, x, y, "QUESTÃO " + number);
        text(stream, x, y - 20, "Calcule a area da figura: x² + 2 = 6.");
        stream.setNonStrokingColor(java.awt.Color.BLUE);
        stream.addRect(x + 10, y - 65, 60, 30); stream.fill();
        stream.setNonStrokingColor(java.awt.Color.BLACK);
        for (int i = 0; i < 5; i++) text(stream, x, y - 90 - i * 16, (char) ('A' + i) + ") Alternativa " + (i + 1));
        stream.setNonStrokingColor(java.awt.Color.GREEN);
        stream.addRect(x + 10, y - 195, 40, 20); stream.fill();
        stream.setNonStrokingColor(java.awt.Color.BLACK);
    }

    static byte[] fixture(boolean columns) throws IOException {
        try (var doc = new PDDocument()) {
            var page = new PDPage(); doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                question(stream, 35, 700, 1);
                question(stream, columns ? 330 : 35, columns ? 700 : 420, 2);
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes); return bytes.toByteArray();
        }
    }

    @Test void extractsOneAndTwoColumnsPreservingRasterAndQuestionBoundaries() throws Exception {
        for (boolean columns : new boolean[]{true, false}) {
            var result = extractor.extract(fixture(columns), "https://example.org/exam.pdf", "Exam", "", 1, deadline());
            assertThat(result.items()).hasSize(2);
            var first = result.items().getFirst();
            assertThat(first.prompt()).contains("QUESTÃO 1", "x²", "E) Alternativa 5").doesNotContain("QUESTÃO 2");
            assertThat(first.contentHtml()).contains("data:image/png;base64,");
            assertThat(first.sourceUrl()).endsWith("#page=1");
            var image = org.jsoup.Jsoup.parse(first.contentHtml()).selectFirst("img");
            byte[] png = java.util.Base64.getDecoder().decode(image.attr("src").split(",", 2)[1]);
            var raster = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            boolean blue = false, green = false;
            for (int y = 0; y < raster.getHeight(); y++) for (int x = 0; x < raster.getWidth(); x++) {
                if ((raster.getRGB(x, y) & 0xffffff) == 0x0000ff) blue = true;
                if ((raster.getRGB(x, y) & 0xffffff) == 0x00ff00) green = true;
            }
            assertThat(blue).as("vector diagram preserved in crop").isTrue();
            assertThat(green).as("diagram below the last option label is not trimmed").isTrue();
        }
    }

    @Test void filtersTopicAndSupportsStartingAtLaterQuestion() throws Exception {
        assertThat(extractor.extract(fixture(true), "https://example.org/e.pdf", "Exam", "area", 2, deadline()).items())
                .singleElement().satisfies(item -> assertThat(item.sourceTitle()).endsWith("questão 2"));
        assertThat(extractor.extract(fixture(true), "https://example.org/e.pdf", "Exam", "biologia", 1, deadline()).items()).isEmpty();
    }

    @Test void refusesMalformedScannedOversizedAndExpiredInput() throws Exception {
        assertThatThrownBy(() -> extractor.extract(new byte[0], "https://example.org/e.pdf", "", "", 1, deadline())).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> extractor.extract(new byte[20_000_001], "https://example.org/e.pdf", "", "", 1, deadline())).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> extractor.extract(fixture(true), "https://example.org/e.pdf", "", "", 1, 0)).isInstanceOf(IOException.class);
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage()); var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            assertThatThrownBy(() -> extractor.extract(bytes.toByteArray(), "https://example.org/e.pdf", "", "", 1, deadline()))
                    .isInstanceOf(IOException.class).hasMessageContaining("OCR");
        }
    }

    @Test void previewsLargeDocumentsAndStillRejectsRotatedInspectedPages() throws Exception {
        try (var doc = new PDDocument()) {
            for (int i = 0; i < 61; i++) doc.addPage(new PDPage());
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/e.pdf", "", "", 1, deadline());
            assertThat(result.items()).isEmpty();
            assertThat(result.warnings()).anyMatch(w -> w.contains("1 a 2 de 61"));
        }
        try (var doc = new PDDocument()) {
            var page = new PDPage(); page.setRotation(90); doc.addPage(page);
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            assertThatThrownBy(() -> extractor.extract(bytes.toByteArray(), "https://example.org/e.pdf", "", "", 1, deadline()))
                    .isInstanceOf(IOException.class).hasMessageContaining("orientação");
        }
    }

    @Test void windowSkipsUnrequestedPagesAndDoesNotExportTruncatedLastQuestion() throws Exception {
        try (var doc = new PDDocument()) {
            for (int p = 0; p < 70; p++) {
                var page = new PDPage();
                doc.addPage(page);
                if (p >= 2) { page.setRotation(90); continue; }
                try (var stream = new PDPageContentStream(doc, page)) {
                    text(stream, 35, 710, (p * 2 + 1) + ". Calcule a probabilidade do evento descrito a seguir.");
                    text(stream, 35, 600, (p * 2 + 2) + ". Determine o valor esperado da distribuicao apresentada.");
                }
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            var result = extractor.extractWindow(bytes.toByteArray(), "https://example.org/large.pdf", "List", "", 1, 1, 2, deadline());
            assertThat(result.items()).hasSize(3);
            assertThat(result.items().getLast().sourceUrl()).endsWith("#page=2");
            assertThat(result.items()).noneMatch(i -> i.sourceTitle().endsWith("questão 4"));
            assertThat(result.warnings()).anyMatch(w -> w.contains("último bloco"));
            var later = extractor.extractWindow(bytes.toByteArray(), "https://example.org/large.pdf", "List", "", 1, 2, 1, deadline());
            assertThat(later.items()).hasSize(1);
            assertThat(later.items().getFirst().id()).isEqualTo(result.items().getLast().id());
            assertThatThrownBy(() -> extractor.extractWindow(bytes.toByteArray(), "https://example.org/large.pdf", "", "", 1, 71, 2, deadline()))
                    .isInstanceOf(IOException.class).hasMessageContaining("página inicial");
        }
    }

    @Test void topicContextAllowsOneDifferentFramingWordWithoutAllowingUnrelatedTopics() throws Exception {
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            try (var stream = new PDPageContentStream(doc, doc.getPage(0))) {
                text(stream, 35, 725, "EXERCICIOS: METABOLISMO ENERGETICO");
                text(stream, 35, 680, "1. Apresente os processos responsaveis pela producao de ATP.");
                text(stream, 35, 600, "2. Compare as duas vias celulares apresentadas anteriormente.");
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            assertThat(extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "estudos metabolismo energetico", 1, deadline()).items()).hasSize(2);
            assertThat(extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "sistema cardiovascular", 1, deadline()).items()).isEmpty();
        }
    }

    @Test void retainsContinuationInTheNextColumn() throws Exception {
        try (var doc = new PDDocument()) {
            var page = new PDPage(); doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                text(stream, 35, 700, "QUESTÃO 1");
                text(stream, 35, 680, "Enunciado autoral que continua na proxima coluna.");
                for (int j = 0; j < 5; j++) text(stream, 330, 700 - j * 16, (char) ('A' + j) + ") Alternativa " + (j + 1));
                question(stream, 330, 500, 2);
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/exam.pdf", "Exam", "", 1, deadline());
            assertThat(result.items()).hasSize(2);
            assertThat(org.jsoup.Jsoup.parse(result.items().getFirst().contentHtml()).select("img")).hasSize(2);
            assertThat(result.items().getFirst().prompt()).contains("E) Alternativa 5").doesNotContain("QUESTÃO 2");
        }
    }

    @Test void removesAbbreviatedAnswersAndRejectsReferencesToAbsentSubitems() throws Exception {
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            try (var stream = new PDPageContentStream(doc, doc.getPage(0))) {
                text(stream, 35, 720, "1. Calcule a area de um quadrado com lado de 4 metros.");
                text(stream, 35, 690, "Resp.: 16 metros quadrados.");
                text(stream, 35, 610, "2. Determine a imagem das funcoes dos itens c, d, e e g.");
                text(stream, 35, 500, "3. Determine o valor pedido no item a abaixo.");
                text(stream, 35, 470, "a) Calcule a soma de 2 com 3.");
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "List", "", 1, deadline());
            assertThat(result.items()).hasSize(2);
            assertThat(result.items().getFirst().prompt()).doesNotContain("Resp", "16 metros");
            assertThat(result.items().getLast().prompt()).contains("item a", "a) Calcule");
            assertThat(result.warnings()).anyMatch(w -> w.contains("contexto"));
        }
    }

    @Test void previewExpandsPastCoverButNeverReadsBeyondSixPages() throws Exception {
        try (var doc = new PDDocument()) {
            for (int i = 0; i < 70; i++) {
                var page = new PDPage(); doc.addPage(page);
                if (i >= 6) page.setRotation(90);
            }
            try (var stream = new PDPageContentStream(doc, doc.getPage(2))) {
                text(stream, 35, 720, "1. Determine o volume do cubo de aresta dois metros.");
                text(stream, 35, 610, "2. Calcule a area da esfera de raio tres metros.");
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            var result = extractor.extractPreview(bytes.toByteArray(), "https://example.org/book.pdf", "List", "", 1, deadline());
            assertThat(result.items()).hasSize(1);
            assertThat(result.items().getFirst().sourceUrl()).endsWith("#page=3");
            assertThat(result.warnings()).anyMatch(w -> w.contains("até seis páginas"));
        }
    }

    @Test void incompleteChoicesAreNotSilentlyExported() throws Exception {
        try (var doc = new PDDocument()) {
            var page = new PDPage(); doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                text(stream, 35, 700, "QUESTÃO 1");
                text(stream, 35, 680, "Este enunciado nao deve aparecer sem todas as alternativas.");
                text(stream, 35, 660, "A) Primeira alternativa apenas.");
                question(stream, 35, 420, 2);
            }
            var bytes = new ByteArrayOutputStream(); doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/exam.pdf", "Exam", "", 1, deadline());
            assertThat(result.items()).hasSize(1);
            assertThat(result.warnings()).anyMatch(w -> w.contains("alternativas incompletas"));
        }
    }

    @Test void tallInlineFormulaBelongsToFollowingQuestionAndFourChoicesAreAccepted() throws Exception {
        try (var doc = new PDDocument()) {
            var page = new PDPage();
            doc.addPage(page);
            try (var stream = new PDPageContentStream(doc, page)) {
                text(stream, 35, 720, "1. Calcule o valor da primeira expressao apresentada.");
                text(stream, 35, 700, "a) Considere x = 2 para realizar o calculo.");
                text(stream, 160, 640, "[1 2 3]");
                stream.setNonStrokingColor(java.awt.Color.RED);
                stream.addRect(155, 652, 55, 2);
                stream.fill();
                stream.setNonStrokingColor(java.awt.Color.BLACK);
                text(stream, 35, 620, "2. Sejam as matrizes. Qual alternativa esta correta?");
                text(stream, 160, 600, "[4 5 6]");
                for (int i = 0; i < 4; i++) text(stream, 35, 570 - i * 16, (char) ('A' + i) + ") Alternativa " + i);
            }
            var bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/list.pdf", "Lista", "", 1, deadline());
            assertThat(result.items()).hasSize(2);
            assertThat(result.items().getFirst().prompt()).doesNotContain("[1 2 3]");
            assertThat(result.items().get(1).prompt()).contains("[1 2 3]", "[4 5 6]", "D) Alternativa 3");
            var image = org.jsoup.Jsoup.parse(result.items().get(1).contentHtml()).selectFirst("img");
            var png = java.util.Base64.getDecoder().decode(image.attr("src").split(",", 2)[1]);
            var crop = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            int redPixels = 0;
            for (int y = 0; y < crop.getHeight(); y++) {
                for (int x = 0; x < crop.getWidth(); x++) {
                    var color = new java.awt.Color(crop.getRGB(x, y));
                    if (color.getRed() > 200 && color.getGreen() < 50) redPixels++;
                }
            }
            assertThat(redPixels).isGreaterThan(250);
        }
    }

    @Test void preservesJpeg2000AndRegistersJbig2Decoder() throws Exception {
        assertThat(javax.imageio.ImageIO.getImageReadersByFormatName("JBIG2").hasNext()).isTrue();
        var source = new java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var graphics = source.createGraphics();
        graphics.setColor(java.awt.Color.RED);
        graphics.fillRect(0, 0, 40, 40);
        graphics.dispose();
        var encoded = new ByteArrayOutputStream();
        assertThat(javax.imageio.ImageIO.write(source, "JPEG2000", encoded)).isTrue();
        try (var doc = new PDDocument()) {
            var page = new PDPage();
            doc.addPage(page);
            var embedded = new org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject(
                    doc, new java.io.ByteArrayInputStream(encoded.toByteArray()),
                    org.apache.pdfbox.cos.COSName.JPX_DECODE, 40, 40, 8,
                    org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB.INSTANCE);
            try (var stream = new PDPageContentStream(doc, page)) {
                question(stream, 35, 700, 1);
                stream.drawImage(embedded, 150, 630, 40, 40);
                question(stream, 35, 420, 2);
            }
            var bytes = new ByteArrayOutputStream();
            doc.save(bytes);
            var result = extractor.extract(bytes.toByteArray(), "https://example.org/exam.pdf", "Exam", "", 1, deadline());
            var image = org.jsoup.Jsoup.parse(result.items().getFirst().contentHtml()).selectFirst("img");
            var png = java.util.Base64.getDecoder().decode(image.attr("src").split(",", 2)[1]);
            var raster = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            boolean red = false;
            for (int y = 0; y < raster.getHeight(); y++) {
                for (int x = 0; x < raster.getWidth(); x++) {
                    int rgb = raster.getRGB(x, y);
                    if ((rgb >> 16 & 255) > 100 && (rgb >> 8 & 255) < 15 && (rgb & 255) < 15) red = true;
                }
            }
            assertThat(red).as("JPEG2000 figure must not silently disappear").isTrue();
        }
    }
}
