package br.com.mundi.search;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.UrlPolicy;
import br.com.mundi.extraction.ExerciseExtractor;
import br.com.mundi.pdf.ExerciseRegistry;
import br.com.mundi.source.Source;
import br.com.mundi.source.SourceCatalog;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExpandedSourcesTest {
    private SourceCatalog configured;
    private final SourceCatalog catalog = mock(SourceCatalog.class);
    private final PageFetcher fetcher = mock(PageFetcher.class);
    private final ExerciseExtractor extractor = new ExerciseExtractor();
    private final SearchService search = new SearchService(catalog, fetcher, extractor, new UrlPolicy(), new ExerciseRegistry());

    @BeforeEach
    void loadConfiguration() throws Exception {
        configured = new SourceCatalog(new ObjectMapper(), new ClassPathResource("sources.json"));
    }

    private Source source(String host) {
        return configured.all().stream().filter(entry -> entry.host().equals(host)).findFirst().orElseThrow();
    }

    @Test
    void pythonFollowsTopicLinksWithoutExerciseWordAndKeepsCodeOutOfSolutions() throws Exception {
        var source = source("exercicios.dunossauro.com");
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("""
                <article><a href='/04_listas/'>Exercícios sobre listas</a>
                <a href='/09_projetos/'>Lista de projetos</a><a href='/10_dados/'>Lista de dados</a>
                <a href='/05_funcoes/'>Exercícios sobre funções</a></article>
                """, source.indexUrl()));
        when(fetcher.fetch(URI.create(source.indexUrl() + "04_listas/"), source)).thenReturn(Jsoup.parse("""
                <article class='md-content__inner'><h4>Exercício 01</h4>
                <p>Faça um programa que percorra a lista <code>[1, 2, 3]</code> e mostre seus elementos.</p>
                <div class='tabbed-set'><label>Resposta</label><pre>print([1, 2, 3])</pre></div>
                <h4>Exercício 02</h4><p>Calcule a soma dos elementos sem alterar a lista original.</p>
                <div class='tabbed-set'><pre>sum(values)</pre></div></article>
                """));
        var result = search.search(new SearchRequest("Python", "listas"));
        assertThat(result.items()).hasSize(2);
        assertThat(result.items().getFirst().contentHtml()).contains("<code>[1, 2, 3]</code>")
                .doesNotContain("print", "Resposta", "sum(values)");
        verify(fetcher, never()).fetch(eq(URI.create(source.indexUrl() + "05_funcoes/")), any());
        verify(fetcher, never()).fetch(eq(URI.create(source.indexUrl() + "09_projetos/")), any());
        verify(fetcher, never()).fetch(eq(URI.create(source.indexUrl() + "10_dados/")), any());
    }

    @Test
    void broadPythonRequestWorksThroughProgrammingAlias() throws Exception {
        var source = source("exercicios.dunossauro.com");
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse(
                "<article><a href='/01_estrutura_sequencial/'>Estrutura sequencial</a></article>", source.indexUrl()));
        when(fetcher.fetch(URI.create(source.indexUrl() + "01_estrutura_sequencial/"), source)).thenReturn(Jsoup.parse("""
                <article class='md-content__inner'><h4>Exercício 01</h4>
                <p>Faça um programa que receba dois números e mostre a soma.</p></article>
                """));
        assertThat(search.search(new SearchRequest("Programação", "Python")).items()).hasSize(1);
        assertThat(search.search(new SearchRequest("Python", "variáveis")).items()).hasSize(1);
    }

    @Test
    void unknownPythonTopicDoesNotReturnUnrelatedExercises() throws Exception {
        var source = source("exercicios.dunossauro.com");
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse(
                "<article><a href='/04_listas/'>Listas</a></article>", source.indexUrl()));
        assertThat(search.search(new SearchRequest("Python", "assunto inexistente xyz")).items()).isEmpty();
        verify(fetcher, times(1)).fetch(any(), any());
    }

    @Test
    void extractsLawQuestionsDirectlyFromDisciplineIndexWithExactlyFourChoices() throws Exception {
        var source = source("conference.quizsocial.com.br");
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("""
                <title>Questões de Direito Constitucional</title><main><article>
                <h3>Questão 1 · OAB · questão 13</h3>
                <p>Sobre as regras do caso apresentado, assinale a afirmativa correta.</p>
                <ol><li><b>A)</b> Primeira opção.</li><li><b>B)</b> Segunda opção.</li>
                <li><b>C)</b> Terceira opção.</li><li><b>D)</b> Quarta opção.</li></ol>
                <p><b>Resposta:</b> A</p><p>Por quê: explicação do gabarito.</p></article></main>
                """, source.indexUrl()));
        var items = search.search(new SearchRequest("Direito", "constitucional")).items();
        assertThat(items).hasSize(1);
        var html = Jsoup.parseBodyFragment(items.getFirst().contentHtml());
        assertThat(html.select(".option")).hasSize(4);
        assertThat(html.text()).doesNotContain("Resposta", "Por quê");
        assertThat(html.select("ol")).isEmpty(); // No double numbering next to A), B), C), D).
    }

    @Test
    void missingLawDisciplineCannotBeReplacedByConstitutionalQuestions() throws Exception {
        var source = source("conference.quizsocial.com.br");
        when(catalog.all()).thenReturn(List.of(source));
        when(fetcher.fetch(URI.create(source.indexUrl()), source)).thenReturn(Jsoup.parse("""
                <title>Direito Constitucional</title><main><article><h3>Questão 1</h3>
                <p>Assinale a alternativa sobre o direito constitucional descrito.</p></article>
                <a href='/oab/disciplina/direito-administrativo/'>Direito Administrativo</a></main>
                """, source.indexUrl()));
        when(fetcher.fetch(URI.create("https://conference.quizsocial.com.br/oab/disciplina/direito-administrativo/"), source))
                .thenThrow(new IOException("HTTP 403"));
        var result = search.search(new SearchRequest("Direito", "administrativo"));
        assertThat(result.items()).isEmpty();
        assertThat(result.warnings()).isNotEmpty();
    }

    @Test
    void addsLetterLabelsWithoutLeakingCorrectAnswerClassesOrHiddenCommentary() {
        var source = source("nominato.app");
        var page = Jsoup.parse("""
                <article class='q'><div class='q-topo'><span>Questão 1</span><span>FGV</span></div>
                <p class='q-enun'>Analise o caso e escolha a alternativa que atende à regra apresentada.</p>
                <ol class='q-alts'><li>Alternativa um</li><li class='certa'>Alternativa dois</li>
                <li>Alternativa três</li><li>Alternativa quatro</li><li>Alternativa cinco</li></ol>
                <details><summary>Ver gabarito</summary><p>Resposta B.</p></details></article>
                """);
        var items = extractor.extract(page, source, source.indexUrl());
        assertThat(items).hasSize(1);
        var html = Jsoup.parseBodyFragment(items.getFirst().contentHtml());
        assertThat(html.select(".option")).hasSize(5);
        assertThat(html.text()).contains("A)", "E)").doesNotContain("Resposta", "gabarito");
        assertThat(html.select(".certa")).isEmpty();
    }
}
