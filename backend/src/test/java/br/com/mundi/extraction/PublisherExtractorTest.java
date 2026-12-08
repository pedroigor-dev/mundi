package br.com.mundi.extraction;

import br.com.mundi.source.SourceCatalog;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PublisherExtractorTest {
    @Autowired SourceCatalog catalog;
    private final ExerciseExtractor extractor = new ExerciseExtractor();

    @Test
    void preservesBrasilEscolaChoicesAndRemovesAnswerAndControls() {
        var source = catalog.all().stream().filter(s -> s.name().equals("Brasil Escola")).findFirst().orElseThrow();
        var page = Jsoup.parse("""
                <section class='questoes-area'><ol><li class='questao-card'>
                <div class='questao-header'>Questão 1</div>
                <div class='questao-enunciado'>Qual astro fornece luz aos planetas do sistema?</div>
                <ul class='questao-opcoes'><li><button class='questao-opcao-btn'>(A) Sol</button></li>
                <li><button class='questao-opcao-btn'>(B) Lua</button></li></ul>
                <div class='questao-resposta'>Gabarito secreto</div>
                <div class='questao-acoes'><button>Ver justificativa</button></div>
                </li></ol></section>
                """);
        var items = extractor.extract(page, source, "https://" + source.host() + "/test");
        assertThat(items).hasSize(1);
        assertThat(items.getFirst().contentHtml()).contains("(A) Sol", "(B) Lua")
                .doesNotContain("button", "Gabarito", "justificativa");
    }

    @Test
    void extractsMultipleMundoEducacaoQuestionsWithoutAnswerLinks() {
        var source = catalog.all().stream().filter(s -> s.name().equals("Mundo Educação")).findFirst().orElseThrow();
        var page = Jsoup.parse("""
                <div class='main__left'><div class='question'>
                <p class='title-exerc'>Questão 1</p><div class='exerc-questoes'>Explique o movimento dos planetas ao redor do Sol.</div>
                <div class='info-box__bottom'>Ver resposta</div></div>
                <div class='question'><p class='title-exerc'>Questão 2</p>
                <div class='exerc-questoes'>Explique a diferença entre uma estrela e um planeta.</div></div></div>
                """);
        var items = extractor.extract(page, source, "https://" + source.host() + "/test");
        assertThat(items).hasSize(2);
        assertThat(items.getFirst().contentHtml()).doesNotContain("Ver resposta", "diferença");
    }
}
