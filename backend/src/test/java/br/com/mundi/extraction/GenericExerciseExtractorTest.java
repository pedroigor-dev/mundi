package br.com.mundi.extraction;

import br.com.mundi.source.Source;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class GenericExerciseExtractorTest {
    private final GenericExerciseExtractor extractor = new GenericExerciseExtractor();
    private final Source source = new Source("example.org", "example.org", "https://example.org/questions",
            "Programação", "body", "h2,p", "script", "generic-pt-v1", null, null, List.of());

    @Test void extractsNumberedQuizHeadingsAndOptionsInListItems() {
        var page = Jsoup.parse("""
                <html lang='pt-BR'><body><ol>
                <li><h2>1. O que é uma referência?</h2><ul><li>Identificação de uma fonte.</li><li>Qualquer título.</li></ul></li>
                <li><h2>2. As referências bibliográficas exigem:</h2><ul><li>Autor e título.</li><li>Somente a cor.</li></ul></li>
                </ol></body></html>
                """);
        var items = extractor.extract(page, source, source.indexUrl());
        assertThat(items).hasSize(2);
        assertThat(items.getFirst().prompt()).contains("referência", "Identificação").doesNotContain("Quais dados");
        assertThat(extractor.extract(Jsoup.parse("<h2>1. Introdução</h2><p>Informações sobre o assunto.</p><h2>2. Histórico</h2><p>Uma descrição.</p>"), source, source.indexUrl())).isEmpty();
    }

    @Test
    void extractsNewSubjectPreservingCodeMathAndImagesWithoutAnswers() {
        var page = Jsoup.parse("""
                <html lang="pt-BR"><body><h2>Exercício 1</h2>
                <p>Escreva um programa que calcule a soma dos números desta lista.</p>
                <pre><code>values = [1, 2, 3]</code></pre><img src="/list.png" onerror="alert(1)">
                <div class="answer">Resposta secreta</div><p>Explicação que não pode entrar.</p>
                <h2>Questão 2</h2><p>Calcule o valor representado nesta fórmula:</p>
                <math><msup><mi>x</mi><mn>2</mn></msup></math>
                <p>Gabarito: 4</p></body></html>
                """);
        var result = extractor.extract(page, source, source.indexUrl());
        assertThat(result).hasSize(2);
        assertThat(result.getFirst().contentHtml()).contains("<pre>", "<code>", "https://example.org/list.png")
                .doesNotContain("onerror", "Resposta secreta", "Explicação");
        assertThat(result.get(1).contentHtml()).contains("<math>").doesNotContain("Gabarito");
    }

    @Test
    void keepsQuestionIncludedInHeading() {
        var result = extractor.extract(Jsoup.parse("<h2>Questão 1: Qual é a diferença entre débito e crédito na contabilidade?</h2>"), source, source.indexUrl());
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().prompt()).contains("débito");
    }

    @Test
    void refusesArticlesDirectoriesAndAnswerOnlyPages() {
        for (String html : List.of("<h1>Introdução à contabilidade</h1><p>Conheça o assunto.</p>",
                "<h2>Exercício 1</h2><p><a href='/answer'>Ver resolução do exercício</a></p>",
                "<h2>Exercício 1</h2><p>Para calcular, use estas respostas do exercício: valores.</p>")) {
            assertThat(extractor.extract(Jsoup.parse(html), source, source.indexUrl())).isEmpty();
        }
    }

    @Test
    void doesNotMislabelEnglishQuestionsAsPortuguese() {
        assertThat(extractor.extract(Jsoup.parse("<html lang='en'><h2>Questão 1</h2><p>What is a relational database?</p></html>"), source, source.indexUrl())).isEmpty();
    }
}
