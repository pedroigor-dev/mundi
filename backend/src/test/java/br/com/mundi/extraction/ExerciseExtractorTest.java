package br.com.mundi.extraction;

import br.com.mundi.source.Source;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ExerciseExtractorTest {
    private final Source source = new Source("Fixture", "example.com", "https://example.com/index", "Matemática",
            "article", "h2,h3", ".answer,script,style,.answer-info,button", "1", ".hidden-content", ".multiple-choice-wrapper", java.util.List.of());
    private final ExerciseExtractor extractor = new ExerciseExtractor();

    @Test
    void extractsStatementsWithoutAnswersAndFlagsImages() {
        var document = Jsoup.parse("""
                <title>Exercícios autorais de teste</title><article>
                <h2>Questão 1</h2><p>Uma turma tem 20 alunos. Metade veio de ônibus. Quantos são?</p>
                <p>a) 5 b) 10 c) 15</p><div class="answer">Resposta correta: 10</div>
                <h2>Questão 2</h2><p>Observe a figura e calcule a área do quadrado representado.</p>
                <figure><img src="square.png"></figure>
                <p>Ver Resposta</p><p>O resultado é 25.</p><h2>Saiba mais</h2><p>Publicidade</p>
                </article>
                """);
        var items = extractor.extract(document, source, "https://example.com/exercises");
        assertThat(items).hasSize(2);
        assertThat(items.getFirst().prompt()).contains("a) 5").doesNotContain("Resposta correta", "Publicidade");
        assertThat(items.get(1).prompt()).doesNotContain("resultado é 25");
        assertThat(items.get(1).requiresImage()).isTrue();
        assertThat(items.getFirst().sourceUrl()).isEqualTo("https://example.com/exercises");
        assertThat(items.getFirst().id()).isEqualTo(extractor.extract(document, source, "https://example.com/exercises").getFirst().id());
    }

    @Test
    void stopsAtAnswerContainerAndIgnoresNestedSolutionsAndPromotions() {
        var document = Jsoup.parse("""
                <article><h2>Questão 1</h2>
                <div class="multiple-choice-wrapper"><p>Qual é a metade do número vinte?</p>
                <p>a) 5 b) 10</p><button>Validar resposta</button><div class="answer-info">Gabarito explicado: 10.</div></div>
                <p>Ferramentas promocionais que não pertencem ao enunciado.</p>
                <h2>Questão 2</h2><p>Calcule um quarto de quarenta e explique seu raciocínio.</p>
                <div class="hidden-content">Solução detalhada.</div><p>Leia também outros artigos.</p>
                </article>
                """);
        var items = extractor.extract(document, source, "https://example.com/exercises");
        assertThat(items).hasSize(2);
        assertThat(items.getFirst().prompt()).contains("a) 5").doesNotContain("Gabarito", "Validar", "promocionais");
        assertThat(items.get(1).prompt()).doesNotContain("Solução", "outros artigos");
    }

    @Test
    void rejectsMissingArticleAndOversizedOrEmptyStatements() {
        assertThat(extractor.extract(Jsoup.parse("<h2>Questão 1</h2><p>Text</p>"), source, "https://example.com")).isEmpty();
        var document = Jsoup.parse("<article><h2>Questão 1</h2><p>" + "x".repeat(4001) + "</p></article>");
        assertThat(extractor.extract(document, source, "https://example.com")).isEmpty();
    }
}
