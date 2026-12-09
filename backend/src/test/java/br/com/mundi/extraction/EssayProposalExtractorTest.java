package br.com.mundi.extraction;

import br.com.mundi.source.Source;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class EssayProposalExtractorTest {
    private final EssayProposalExtractor extractor = new EssayProposalExtractor();
    private final Source source = new Source("Example", "example.org", "https://example.org/proposta", "Redação",
            "body", "p", "script", "generic-pt-v1", null, null, List.of());

    private static final String SUPPORT = """
            <h2>Texto I</h2><p>Texto autoral para teste: os moradores debatem os efeitos das enchentes
            e a responsabilidade compartilhada na preservação do meio ambiente e na sustentabilidade urbana.</p>
            <p>Fonte: levantamento fictício usado apenas neste teste.</p>
            <h2>Texto II</h2><figure><img src='/chart.png'><figcaption>Gráfico autoral.</figcaption></figure>
            """;
    private static final String COMMAND = """
            <h2>Proposta de redação</h2><p>A partir dos textos motivadores, redija um texto dissertativo-argumentativo
            sobre o tema Meio ambiente e sustentabilidade, apresentando uma proposta de intervenção.</p>
            """;

    @Test void keepsSourceTextsFiguresAndCommandButExcludesModelAndSidebar() {
        var page = Jsoup.parse("<html lang='pt-BR'><title>Proposta de redação</title><article>" + SUPPORT + COMMAND
                + "<h2>Redação-modelo</h2><p>RESPOSTA QUE NÃO PODE ENTRAR</p></article>"
                + "<aside>Outras matérias</aside></html>");
        var items = extractor.extract(page, source, source.indexUrl(), "Meio ambiente e sustentabilidade");
        assertThat(items).hasSize(1);
        assertThat(items.getFirst().extractorVersion()).isEqualTo("essay-v1");
        assertThat(items.getFirst().contentHtml()).contains("Texto I", "Fonte:", "https://example.org/chart.png", "redija")
                .doesNotContain("RESPOSTA QUE", "Outras matérias");
        assertThat(items.getFirst().requiresImage()).isTrue();
    }

    @Test void supportsCommandBeforeSourceTexts() {
        var page = Jsoup.parse("<main>" + COMMAND + SUPPORT + "<h2>Dicas para escrever</h2><p>DICA</p></main>");
        var items = extractor.extract(page, source, source.indexUrl(), "Meio ambiente");
        assertThat(items).hasSize(1);
        assertThat(items.getFirst().prompt()).contains("Texto I", "Texto II").doesNotContain("DICA");
    }

    @Test void rejectsMissingSupportTextsEvenWhenCommandMentionsThem() {
        assertThat(extractor.extract(Jsoup.parse(COMMAND), source, source.indexUrl(), "Meio ambiente")).isEmpty();
    }

    @Test void doesNotExportIncompleteSupportingImages() {
        var html = SUPPORT.replace("/chart.png", "https://unknown-cdn.example/chart.png") + COMMAND;
        assertThat(extractor.extract(Jsoup.parse(html), source, source.indexUrl(), "Meio ambiente")).isEmpty();
    }

    @Test void rejectsArticlesReadyMadeEssaysAndMultipleChoiceExercises() {
        for (String html : List.of("<h2>Meio ambiente</h2><p>Conheça as causas da poluição.</p>",
                "<h2>Redação pronta</h2>" + COMMAND + SUPPORT,
                "<h2>Questão 1</h2><p>Qual é a definição de sustentabilidade?</p><p>A) alternativa B) alternativa</p>")) {
            assertThat(extractor.extract(Jsoup.parse(html), source, source.indexUrl(), "Meio ambiente")).isEmpty();
        }
    }

    @Test void checksTopicWithinExtractedContentRatherThanNavigation() {
        var page = Jsoup.parse("<nav>Inteligência artificial</nav><article>" + SUPPORT + COMMAND + "</article>");
        assertThat(extractor.extract(page, source, source.indexUrl(), "Inteligência artificial")).isEmpty();
    }

    @Test void handlesOtherWritingTopicsWithoutRegisteringATheme() {
        var page = Jsoup.parse("<article><h2>Proposta de redação</h2><p>Escreva uma carta ao conselho escolar sobre"
                + " a importância da inclusão digital, defendendo sua posição com argumentos e propondo ações concretas.</p></article>");
        assertThat(extractor.extract(page, source, source.indexUrl(), "Inclusão digital")).hasSize(1);
    }

    @Test void keepsBlockquoteOnceAndRejectsNonPortuguesePages() {
        var page = Jsoup.parse("<article><h2>Texto I</h2><blockquote><p>" + "Texto autoral sobre meio ambiente. ".repeat(4)
                + "</p></blockquote>" + COMMAND + "</article>");
        var item = extractor.extract(page, source, source.indexUrl(), "Meio ambiente").getFirst();
        assertThat(item.contentHtml().split("<blockquote>", -1)).hasSize(2);
        page.selectFirst("html").attr("lang", "en");
        assertThat(extractor.extract(page, source, source.indexUrl(), "Meio ambiente")).isEmpty();
    }

    @Test void keepsThemeAndInstructionsInSeparateHeadings() {
        var page = Jsoup.parse("<main>" + SUPPORT + "<h3>PROPOSTA DE REDAÇÃO: A partir do material de apoio, redija"
                + " um texto dissertativo-argumentativo sobre o tema:</h3><h2>Meio ambiente e sustentabilidade.</h2>"
                + "<h3>Apresente proposta de intervenção que respeite os direitos humanos.</h3><h2>Redação-modelo</h2><p>RESPOSTA</p></main>");
        var items = extractor.extract(page, source, source.indexUrl(), "Meio ambiente");
        assertThat(items).hasSize(1);
        assertThat(items.getFirst().prompt()).contains("Meio ambiente e sustentabilidade", "Apresente proposta").doesNotContain("RESPOSTA");
        assertThat(extractor.extract(Jsoup.parse("<main>" + SUPPORT
                + "<p>Redija um texto dissertativo sobre o tema:</p></main>"), source, source.indexUrl(), "Meio ambiente")).isEmpty();
    }
}
