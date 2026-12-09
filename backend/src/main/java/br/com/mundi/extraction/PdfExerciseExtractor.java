package br.com.mundi.extraction;

import br.com.mundi.search.SearchResult.Exercise;
import br.com.mundi.search.TextSearch;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.jsoup.nodes.Entities;
import org.springframework.stereotype.Component;

/** Digital, upright exam PDFs. Keep visual content instead of rebuilding mathematical notation. */
@Component
public class PdfExerciseExtractor {
    public static final String VERSION = "pdf-crop-v2";
    private static final Pattern NUMBER = Pattern.compile("^(?:quest[aã]o\\s*)?(\\d{1,3})[.)º°:]?\\s*$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern INLINE_NUMBER = Pattern.compile("^(?:(?:quest[aã]o|exerc[ií]cio)\\s*)?(\\d{1,3})[.)]\\s+.{3,}$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern TASK = Pattern.compile("(?s).*\\b(calcule|calcular|determine|determinar|encontre|encontrar|seja|sejam|considere|descreva|escreva|escrever|represente|verifique|verificar|mostre|mostrar|prove|explique|qual|quais|dados|dado|resolva|organize|apresente|esboce|identifique|compare|classifique|analise|justifique|complete|de um exemplo)\\b.*");
    private record Glyph(String text, float x, float y, float width, float height, boolean bold) { }
    private record Line(String text, float x, float y, float height, boolean bold) { }
    private record Segment(int page, float left, float right, float top, float bottom, List<Line> lines) { }
    private record Marker(int segment, float y, int number) { }
    private record PageText(int page, float width, float height, List<Glyph> glyphs) { }
    public record Result(List<Exercise> items, List<String> warnings) { }

    public synchronized Result extract(byte[] bytes, String url, String title, String topic, int firstQuestion,
                                       long deadline) throws IOException {
        return extractRange(bytes, url, title, topic, firstQuestion, 1, 0, deadline);
    }

    /** Search previews inspect only the requested pages, regardless of the document's page count. */
    public synchronized Result extractWindow(byte[] bytes, String url, String title, String topic, int firstQuestion,
                                             int firstPage, int pageCount, long deadline) throws IOException {
        if (firstPage < 1 || pageCount < 1 || pageCount > 60) throw new IOException("Intervalo de páginas inválido.");
        return extractRange(bytes, url, title, topic, firstQuestion, firstPage, pageCount, deadline);
    }

    /** Begin with two pages; a bounded retry can get past covers and long introductory blocks. */
    public synchronized Result extractPreview(byte[] bytes, String url, String title, String topic, int firstQuestion,
                                              long deadline) throws IOException {
        var initial = extractRange(bytes, url, title, topic, firstQuestion, 1, 2, deadline);
        if (!initial.items().isEmpty() || System.nanoTime() + Duration.ofSeconds(3).toNanos() >= deadline) return initial;
        var expanded = extractRange(bytes, url, title, topic, firstQuestion, 1, 6, deadline);
        var warnings = new LinkedHashSet<>(expanded.warnings());
        warnings.add("PDF: sem questões nas duas primeiras páginas; leitura ampliada para até seis páginas.");
        return new Result(expanded.items(), List.copyOf(warnings));
    }

    private Result extractRange(byte[] bytes, String url, String title, String topic, int firstQuestion,
                                int firstPage, int requestedPages, long deadline) throws IOException {
        if (bytes.length > 20_000_000) throw new IOException("PDF excede 20 MB.");
        try (var document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted() || !document.getCurrentAccessPermission().canExtractContent())
                throw new IOException("PDF protegido não pode ser extraído.");
            int totalPages = document.getNumberOfPages();
            if (firstPage > totalPages) throw new IOException("A página inicial está além do fim do PDF.");
            int pageCount = requestedPages == 0 ? (totalPages > 60 ? 2 : totalPages) : requestedPages;
            int endPage = Math.min(totalPages, firstPage - 1 + pageCount);
            boolean truncated = endPage < totalPages;
            var warnings = new LinkedHashSet<String>();
            if (truncated || firstPage > 1) warnings.add("PDF: analisadas somente as páginas " + firstPage + " a "
                    + endPage + " de " + totalPages + ". Outras questões podem estar nas páginas seguintes.");
            var segments = new ArrayList<Segment>();
            var markers = new ArrayList<Marker>();
            Marker answerStart = null;
            var pageTexts = new ArrayList<PageText>();
            boolean columns = false;
            for (int page = firstPage - 1; page < endPage; page++) {
                checkTime(deadline);
                var pdPage = document.getPage(page);
                float width = pdPage.getCropBox().getWidth(), height = pdPage.getCropBox().getHeight();
                if (pdPage.getRotation() != 0 || width < 200 || height < 200 || width > 900 || height > 1200)
                    throw new IOException("PDF com orientação ou tamanho de página não suportado.");
                var reader = new Positions();
                reader.setStartPage(page + 1); reader.setEndPage(page + 1); reader.getText(document);
                var left = lines(reader.glyphs, 0, width / 2);
                var right = lines(reader.glyphs, width / 2, width);
                columns |= right.stream().anyMatch(line -> marker(line, height, width / 2, width) > 0)
                        && left.stream().anyMatch(line -> marker(line, height, 0, width / 2) > 0);
                pageTexts.add(new PageText(page, width, height, reader.glyphs));
            }
            for (int page = 0; page < pageTexts.size(); page++) {
                var pageText = pageTexts.get(page);
                float width = pageText.width, height = pageText.height;
                var groups = columns
                        ? List.of(lines(pageText.glyphs, 0, width / 2), lines(pageText.glyphs, width / 2, width))
                        : List.of(lines(pageText.glyphs, 0, width));
                for (int col = 0; col < groups.size(); col++) {
                    float x0 = columns && col == 1 ? width / 2 : 0;
                    float x1 = columns && col == 0 ? width / 2 : width;
                    var body = groups.get(col).stream().filter(line -> line.y > 42 && line.y < height - 38
                            && line.height > 3 && !header(line.text)).toList();
                    int segment = segments.size();
                    segments.add(new Segment(pageText.page, x0 + 2, x1 - 1, 42, height - 38, body));
                    for (int lineIndex = 0; lineIndex < body.size(); lineIndex++) {
                        var line = body.get(lineIndex);
                        if (answerStart != null) break;
                        if (TextSearch.normalize(line.text).matches("^(respostas|resolucoes|solucoes|gabarito|referencias)(\\s.*|:)?$")) {
                            answerStart = new Marker(segment, line.y - line.height - 3, -1);
                            break;
                        }
                        int number = marker(line, height, x0, x1);
                        if (number > 0) markers.add(new Marker(segment, questionTop(body, lineIndex), number));
                    }
                }
            }
            if (markers.size() < 2) {
                if (truncated || firstPage > 1) {
                    warnings.add("Não reconhecemos uma sequência de questões no trecho analisado. Ele pode conter capa, introdução ou um formato não suportado.");
                    return new Result(List.of(), List.copyOf(warnings));
                }
                throw new IOException("Não reconhecemos questões numeradas neste PDF. Digitalizações sem texto precisam de OCR, ainda não disponível.");
            }
            var firstMarker = markers.getFirst();
            boolean topicalList = TextSearch.tokens(topic).size() >= 2
                    && segments.get(firstMarker.segment).lines.stream()
                    .filter(line -> line.y < firstMarker.y).anyMatch(line -> specificListHeading(line.text, topic));
            var items = new ArrayList<Exercise>();
            var renderer = new PDFRenderer(document);
            renderer.setSubsamplingAllowed(true);
            BufferedImage rendered = null;
            int renderedPage = -1;
            int totalBytes = 0;
            for (int i = 0; i < markers.size() && items.size() < 20; i++) {
                checkTime(deadline);
                var start = markers.get(i);
                if (start.number < firstQuestion) continue;
                var next = i + 1 < markers.size() ? markers.get(i + 1) : null;
                var end = next == null ? answerStart : next;
                if (end == null && truncated) {
                    warnings.add("O último bloco do trecho foi omitido porque pode continuar na próxima página.");
                    continue;
                }
                // Broken numbering frequently indicates tables, page numbers or a new non-question section.
                if (next != null && next.number != start.number + 1) {
                    warnings.add("Alguns blocos com numeração ambígua foram omitidos. Confira o caderno original.");
                    continue;
                }
                int last = end == null ? start.segment : end.segment;
                if (last - start.segment > 2) continue;
                var crops = new ArrayList<Segment>();
                var text = new StringBuilder();
                for (int s = start.segment; s <= last; s++) {
                    var part = segments.get(s);
                    float top = s == start.segment ? start.y : part.top;
                    float bottom = end != null && s == end.segment ? end.y - 2 : part.bottom;
                    final float endOfQuestion = bottom;
                    var solution = part.lines.stream().filter(line -> line.y > top && line.y < endOfQuestion)
                            .filter(line -> TextSearch.normalize(line.text).matches("^(?:(solucao|resolucao|resposta)(\\s*:.*)?|resp\\.\\s*:?.*)$"))
                            .findFirst();
                    if (solution.isPresent()) bottom = solution.get().y - solution.get().height - 3;
                    if (bottom - top < 8) continue;
                    final float cropBottom = bottom;
                    var content = part.lines.stream().filter(line -> line.y > top && line.y < cropBottom).toList();
                    if (content.isEmpty()) continue;
                    content.forEach(line -> text.append(line.text).append('\n'));
                    // Do not trim to the last text baseline: an alternative may be a diagram below its label.
                    crops.add(new Segment(part.page, part.left, part.right, top, bottom, content));
                    if (solution.isPresent()) break;
                }
                String prompt = text.toString().strip();
                if (prompt.length() < 30 || TextSearch.normalize(prompt).contains("gabarito")) continue;
                var dependency = Pattern.compile("\\b(?:exercicio|questao)\\s+(\\d+)\\b").matcher(TextSearch.normalize(prompt));
                boolean missingContext = false;
                while (dependency.find()) {
                    if (dependency.start() > 20 && Integer.parseInt(dependency.group(1)) != start.number) missingContext = true;
                }
                var referencedItem = Pattern.compile("\\bitens?\\s+([a-z])\\b").matcher(TextSearch.normalize(prompt));
                while (referencedItem.find()) {
                    String label = referencedItem.group(1);
                    if (!Pattern.compile("(?im)^\\s*\\(?" + label + "[).]\\s+").matcher(prompt).find()) missingContext = true;
                }
                if (missingContext) {
                    warnings.add("Questões que dependem de outros exercícios foram omitidas para não perder contexto.");
                    continue;
                }
                // Objective questions may have two to five choices; gaps are never accepted.
                int optionCount = 0;
                boolean gap = false;
                boolean seenMissing = false;
                for (char option = 'A'; option <= 'E'; option++) {
                    boolean present = Pattern.compile("(?m)^\\s*\\(?" + option + "(?:[).\\s]|$)").matcher(prompt).find();
                    if (present) {
                        optionCount++;
                        if (seenMissing) gap = true;
                    } else seenMissing = true;
                }
                boolean complete = optionCount >= 2 && !gap;
                boolean hasOptions = Pattern.compile("(?m)^\\s*\\(?[A-E](?:[).]|[ \\t]+[^=+\\-\\s])").matcher(prompt).find();
                boolean openQuestion = !hasOptions && TASK.matcher(TextSearch.normalize(prompt)).matches();
                if (!complete && !openQuestion) {
                    warnings.add("Questões com alternativas incompletas ou enunciado não reconhecido foram omitidas.");
                    continue;
                }
                if (!topic.isBlank() && !topicalList && !TextSearch.matchesApproximately(prompt, topic)) continue;
                var html = new StringBuilder("<p>Recorte da questão ").append(start.number)
                        .append(" do PDF original. Imagens, fórmulas e texto do recorte permanecem no idioma original.</p>");
                for (var crop : crops) {
                    checkTime(deadline);
                    if (renderedPage != crop.page) {
                        validateImages(document.getPage(crop.page).getResources(), new HashSet<>(), 0);
                        rendered = renderer.renderImageWithDPI(crop.page, 144);
                        renderedPage = crop.page;
                    }
                    int x = Math.max(0, (int) (crop.left * 2)), y = Math.max(0, (int) (crop.top * 2));
                    int w = Math.min(rendered.getWidth() - x, (int) ((crop.right - crop.left) * 2));
                    int h = Math.min(rendered.getHeight() - y, (int) ((crop.bottom - crop.top) * 2));
                    var output = new ByteArrayOutputStream();
                    ImageIO.write(rendered.getSubimage(x, y, w, h), "png", output);
                    if (output.size() > 1_000_000 || totalBytes + output.size() > 7_000_000)
                        throw new IOException("Os recortes excedem o limite de memória. Importe a partir de outra questão.");
                    totalBytes += output.size();
                    html.append("<figure><img class='pdf-crop' src='data:image/png;base64,")
                            .append(Base64.getEncoder().encodeToString(output.toByteArray())).append("' alt='")
                            .append(Entities.escape(prompt).replace("'", "&#39;")).append("'/></figure>");
                }
                String source = url + "#page=" + (segments.get(start.segment).page + 1);
                String id = UUID.nameUUIDFromBytes((url + ":" + segments.get(start.segment).page + ":"
                        + segments.get(start.segment).left + ":" + start.y + ":" + start.number + ":" + VERSION)
                        .getBytes(StandardCharsets.UTF_8)).toString();
                items.add(new Exercise(id, prompt, source, java.net.URI.create(url).getHost(),
                        title + " — questão " + start.number, VERSION, true, html.toString(), List.of()));
            }
            warnings.add("PDF: recortes visuais do original, sem tradução interna. Revise limites, textos compartilhados e alternativas antes de usar.");
            if (items.isEmpty()) warnings.add("Nenhuma questão completa correspondeu ao filtro neste PDF.");
            return new Result(List.copyOf(items), List.copyOf(warnings));
        } catch (IllegalArgumentException exception) {
            throw new IOException("PDF inválido ou layout não suportado.", exception);
        }
    }

    private static int marker(Line line, float height, float left, float right) {
        if (line.y < 42 || line.y > height - 38 || line.x > left + (right - left) * .27) return -1;
        var match = NUMBER.matcher(line.text.strip());
        var inline = INLINE_NUMBER.matcher(line.text.strip());
        if (inline.matches() && (line.bold || TASK.matcher(TextSearch.normalize(line.text)).matches()
                || line.text.matches("^\\d{1,3}[.)]\\s+\\p{Lu}.*"))) {
            return Integer.parseInt(inline.group(1));
        }
        if (!TextSearch.normalize(line.text).startsWith("questao") && !line.bold) return -1;
        return match.matches() ? Integer.parseInt(match.group(1)) : -1;
    }

    private static boolean specificListHeading(String heading, String topic) {
        if (!TextSearch.normalize(heading).matches(".*(exercic|quest|lista|prova).*")) return false;
        var metadata = Set.of("lista", "listas", "exercicio", "exercicios", "questao", "questoes", "prova", "provas",
                "resolvido", "resolvidos", "proposto", "propostos", "revisao", "funcoes", "funcao");
        var words = TextSearch.tokens(heading).stream()
                .filter(word -> !metadata.contains(word) && !word.matches("\\d+")).toList();
        var requested = TextSearch.tokens(topic);
        long matched = requested.stream().filter(word -> TextSearch.matchesApproximately(heading, word)).count();
        long relevant = words.stream().filter(word -> TextSearch.matchesApproximately(topic, word)).count();
        // A mixed-topic list (e.g. supply/demand AND revenue/cost) cannot validate every question.
        return matched >= 2 && matched * 3 >= requested.size() * 2
                && !words.isEmpty() && relevant * 3 >= words.size() * 2;
    }

    private static boolean header(String text) {
        String value = TextSearch.normalize(text);
        return value.equals("exame nacional do ensino medio") || value.matches("enem\\s*\\d{4}.*")
                || value.equals("fgv conhecimento");
    }

    private static float questionTop(List<Line> lines, int index) {
        var marker = lines.get(index);
        float top = marker.y - marker.height - 3;
        int firstMathRow = index;
        // Tall inline matrices can begin above the baseline of "4. Sejam ...".
        // Include the immediately preceding, right-indented math rows in that question.
        for (int i = index - 1; i >= 0; i--) {
            var row = lines.get(i);
            if (marker.y - row.y > 90 || row.x < marker.x + 30
                    || TextSearch.normalize(row.text).matches(".*[a-z]{3,}.*")) break;
            // Vector brackets can extend above the font's reported text height.
            top = Math.min(top, Math.max(42, row.y - row.height - 10));
            firstMathRow = i;
        }
        // Extra bracket padding must not consume the preceding question's final line.
        if (firstMathRow < index && firstMathRow > 0)
            top = Math.max(top, lines.get(firstMathRow - 1).y + 6);
        return top;
    }

    private static void validateImages(org.apache.pdfbox.pdmodel.PDResources resources,
                                       Set<org.apache.pdfbox.cos.COSBase> seen, int depth) throws IOException {
        if (resources == null) return;
        if (depth > 12) throw new IOException("PDF com recursos aninhados demais.");
        for (var name : resources.getXObjectNames()) {
            var object = resources.getXObject(name);
            if (!seen.add(object.getCOSObject())) continue;
            if (seen.size() > 300) throw new IOException("Página com recursos demais.");
            if (object instanceof org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image) {
                if ((long) image.getWidth() * image.getHeight() > 20_000_000)
                    throw new IOException("Imagem interna do PDF excede o limite de pixels.");
                // PDFRenderer logs image decoding errors and otherwise leaves a blank area.
                // Decode first so a missing codec or corrupt image fails the import explicitly.
                if (image.getImage() == null) throw new IOException("Uma imagem do PDF não pôde ser preservada.");
            } else if (object instanceof org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject form) {
                validateImages(form.getResources(), seen, depth + 1);
            }
        }
    }

    private static List<Line> lines(List<Glyph> glyphs, float left, float right) {
        var sorted = glyphs.stream().filter(g -> g.x >= left && g.x < right)
                .sorted(Comparator.comparingDouble(Glyph::y).thenComparingDouble(Glyph::x)).toList();
        var rows = new ArrayList<List<Glyph>>();
        for (var glyph : sorted) {
            if (rows.isEmpty() || Math.abs(rows.getLast().getFirst().y - glyph.y) > 2) rows.add(new ArrayList<>());
            rows.getLast().add(glyph);
        }
        var result = new ArrayList<Line>();
        for (var row : rows) {
            row.sort(Comparator.comparingDouble(Glyph::x));
            var text = new StringBuilder();
            float end = row.getFirst().x;
            for (var glyph : row) {
                if (glyph.x - end > 1.5) text.append(' ');
                text.append(glyph.text); end = glyph.x + glyph.width;
            }
            result.add(new Line(text.toString().strip(), row.getFirst().x, row.getFirst().y,
                    (float) row.stream().mapToDouble(Glyph::height).max().orElse(10), row.getFirst().bold));
        }
        return result;
    }

    private static void checkTime(long deadline) throws IOException {
        if (System.nanoTime() > deadline || Thread.currentThread().isInterrupted())
            throw new IOException("A extração do PDF excedeu o tempo disponível.");
    }

    private static class Positions extends PDFTextStripper {
        final List<Glyph> glyphs = new ArrayList<>();
        Positions() throws IOException { }
        @Override protected void processTextPosition(TextPosition t) {
            if (glyphs.size() >= 100_000) throw new IllegalArgumentException("Página com texto excessivo.");
            if (t.getFontSizeInPt() < 3) return; // Ignore microprint watermarks in the text index, not in the raster.
            glyphs.add(new Glyph(t.getUnicode(), t.getXDirAdj(), t.getYDirAdj(), t.getWidthDirAdj(), t.getHeightDir(),
                    t.getFont().getName().toLowerCase(Locale.ROOT).contains("bold")));
        }
    }
}
