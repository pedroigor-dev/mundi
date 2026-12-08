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
        var html = new StringBuilder("<html><head><meta charset='UTF-8'/><title>Mundi - Caderno de questões</title><style>")
                .append(css).append("</style></head><body>")
                .append("<div class='running-header'>mundi. <span>CADERNO DE QUESTÕES</span></div>")
                .append("<div class='masthead'><div class='brand'>mundi<span>.</span></div><div class='eyebrow'>ESTUDO COM DIREÇÃO</div>")
                .append("<h1>Caderno de questões</h1><p>").append(escape(request.subject()))
                .append(" <span class='separator'>/</span> ").append(escape(request.topic())).append("</p></div>")
                .append("<table class='candidate'><tr><td colspan='2'>NOME <span class='write-line'>________________________________________________________</span></td></tr>")
                .append("<tr><td>TURMA _______________________</td><td>DATA ______ / ______ / __________</td></tr></table>")
                .append("<div class='instructions'><strong>ANTES DE COMEÇAR</strong><p>Leia os enunciados com atenção. Nas questões objetivas, assinale a alternativa solicitada. Use o espaço de resolução para seus cálculos.</p>")
                .append("<p>Material de estudo com ").append(questions.size())
                .append(questions.size() == 1 ? " questão selecionada." : " questões selecionadas.")
                .append(" Não é uma prova oficial. Referências ao final.</p></div>");

        for (int i = 0; i < questions.size(); i++) {
            var question = questions.get(i);
            html.append("<div class='question'><h2>QUESTÃO ").append(String.format("%02d", i + 1))
                    .append(" <span>").append(escape(request.subject())).append("</span></h2>")
                    .append("<div class='question-body'>").append(question.html()).append("</div>")
                    .append("<div class='question-source'>Fonte: ").append(escape(question.exercise().sourceName()))
                    .append(" · referência ").append(i + 1).append("</div>")
                    .append("<div class='workspace'><span>RESOLUÇÃO / ANOTAÇÕES</span><div></div><div></div></div></div>");
        }
        html.append("<div class='references'><h2>Referências das questões</h2><p>Consulte as páginas originais para autoria, contexto e resoluções. O conteúdo pertence às respectivas fontes.</p><ol>");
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
