package br.com.mundi.pdf;

import br.com.mundi.search.SearchResult.Exercise;
import com.openhtmltopdf.mathmlsupport.MathMLDrawer;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.svgsupport.BatikSVGDrawer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.jsoup.nodes.Entities;
import org.springframework.stereotype.Component;

@Component
public class ExamPdfRenderer {
    public record Question(Exercise exercise, String html) {
    }

    public byte[] render(ExamRequest request, List<Question> questions) throws IOException {
        String css;
        try (var input = getClass().getResourceAsStream("/pdf/exam.css")) {
            if (input == null) throw new IOException("Layout PDF não encontrado.");
            css = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        boolean english = "en-US".equals(request.language());
        if (english) {
            css = css.replace("CADERNO DE ESTUDO", "STUDY BOOKLET")
                    .replace("PÁGINA ", "PAGE ").replace(" DE ", " OF ");
        }
        var html = new StringBuilder((english ? "<html lang='en-US'><head><meta charset='UTF-8'/><title>Mundi - Practice booklet</title><style>" : "<html><head><meta charset='UTF-8'/><title>Mundi - Caderno de questões</title><style>"))
                .append(css).append("</style></head><body>")
                .append((english ? "<div class='running-header'>mundi. <span>PRACTICE BOOKLET</span></div>" : "<div class='running-header'>mundi. <span>CADERNO DE QUESTÕES</span></div>"))
                .append((english ? "<div class='masthead'><div class='brand'>mundi<span>.</span></div><div class='eyebrow'>FOCUSED STUDY</div>" : "<div class='masthead'><div class='brand'>mundi<span>.</span></div><div class='eyebrow'>ESTUDO COM DIREÇÃO</div>"))
                .append((english ? "<h1>Practice booklet</h1><p>" : "<h1>Caderno de questões</h1><p>")).append(escape(request.subject()))
                .append(" <span class='separator'>/</span> ").append(escape(request.topic())).append("</p></div>")
                .append((english ? "<table class='candidate'><tr><td colspan='2'>NAME <span class='write-line'>________________________________________________________</span></td></tr>" : "<table class='candidate'><tr><td colspan='2'>NOME <span class='write-line'>________________________________________________________</span></td></tr>"))
                .append((english ? "<tr><td>CLASS _______________________</td><td>DATE ______ / ______ / __________</td></tr></table>" : "<tr><td>TURMA _______________________</td><td>DATA ______ / ______ / __________</td></tr></table>"))
                .append((english ? "<div class='instructions'><strong>BEFORE YOU BEGIN</strong><p>Read each question carefully. For multiple-choice questions, select the requested option. Use the working space for your calculations.</p>" : "<div class='instructions'><strong>ANTES DE COMEÇAR</strong><p>Leia os enunciados com atenção. Nas questões objetivas, assinale a alternativa solicitada. Use o espaço de resolução para seus cálculos.</p>"))
                .append((english ? "<p>Study material with " : "<p>Material de estudo com ")).append(questions.size())
                .append(questions.size() == 1 ? (english ? " selected question." : " questão selecionada.") : (english ? " selected questions." : " questões selecionadas."))
                .append((english ? " This is not an official exam. References are listed at the end.</p><p>Automatically translated. Review technical terms before use. Formulas and text within images are preserved in their original language.</p></div>" : " Não é uma prova oficial. Referências ao final.</p></div>"));

        for (int i = 0; i < questions.size(); i++) {
            var question = questions.get(i);
            boolean essay = question.exercise().extractorVersion().startsWith("essay-");
            html.append(essay ? "<div class='question essay'><h2>" : "<div class='question'><h2>")
                    .append(essay ? (english ? "WRITING TASK " : "PROPOSTA ") : (english ? "QUESTION " : "QUESTÃO "))
                    .append(String.format("%02d", i + 1))
                    .append(" <span>").append(escape(request.subject())).append("</span></h2>")
                    .append("<div class='question-body'>").append(question.html()).append("</div>")
                    .append((english ? "<div class='question-source'>Source: " : "<div class='question-source'>Fonte: ")).append(escape(question.exercise().sourceName()))
                    .append((english ? " · reference " : " · referência ")).append(i + 1).append("</div>")
                    .append((english ? "<div class='workspace'><span>WORKING SPACE / NOTES</span><div></div><div></div></div></div>" : "<div class='workspace'><span>RESOLUÇÃO / ANOTAÇÕES</span><div></div><div></div></div></div>"));
        }
        html.append((english ? "<div class='references'><h2>Question references</h2><p>See the original pages for authorship, context and solutions. Content belongs to the respective sources. Original publication titles are retained.</p><ol>" : "<div class='references'><h2>Referências das questões</h2><p>Consulte as páginas originais para autoria, contexto e resoluções. O conteúdo pertence às respectivas fontes.</p><ol>"));
        for (var question : questions) {
            String url = question.exercise().sourceUrl();
            html.append("<li><strong>").append(escape(question.exercise().sourceTitle())).append("</strong><br/>")
                    .append("<a href='").append(escape(url)).append("'>").append(escape(url)).append("</a></li>");
        }
        html.append("</ol></div></body></html>");
        var document = Jsoup.parse(html.toString());
        var output = new ByteArrayOutputStream();
        try (var svg = new BatikSVGDrawer(); var math = new MathMLDrawer()) {
            var builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withW3cDocument(new W3CDom().fromJsoup(document), null);
            // All raster assets are embedded beforehand. The renderer cannot fetch URLs or local files.
            builder.useUriResolver((base, uri) -> uri != null && uri.startsWith("data:image/png;base64,") ? uri : null);
            builder.useSVGDrawer(svg);
            builder.useMathMLDrawer(math);
            builder.useFont(() -> getClass().getResourceAsStream("/pdf/fonts/Vera.ttf"), "Mundi", 400, FontStyle.NORMAL, true);
            builder.useFont(() -> getClass().getResourceAsStream("/pdf/fonts/VeraBd.ttf"), "Mundi", 700, FontStyle.NORMAL, true);
            builder.toStream(output);
            builder.run();
        } catch (Exception exception) {
            throw new IOException("Não foi possível diagramar o documento.", exception);
        }
        return output.toByteArray();
    }

    private static String escape(String value) {
        return Entities.escape(value).replace("'", "&#39;").replace("\"", "&quot;");
    }
}
