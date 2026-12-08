package br.com.mundi.search;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;

class TextSearchTest {
    @ParameterizedTest
    @CsvSource({
            "Exercícios de frações,fracoes", "Fração, frações", "Crase, CRASE",
            "Segunda Guerra Mundial, segunda   guerra mundial", "Células, celula",
            "Equação do segundo grau, equação do 2º grau", "Equação do primeiro grau, equacao 1 grau",
            "Revolução Francesa, revolucao francesa", "Equações, equacao"})
    void matchesAccentsCasePluralWhitespaceAndDegrees(String title, String query) {
        assertThat(TextSearch.matches(title, query)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"Crase,craze", "Frações,fracoss", "Frações,fraçõess", "História,histora",
            "Matemática,matemtica", "Crase,carse", "Porcentagem,porcentagen"})
    void toleratesBoundedSpellingErrors(String title, String query) {
        assertThat(TextSearch.matchesApproximately(title, query)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"Capitalismo, capital", "Revolução Russa, revolução francesa",
            "Primeira Guerra Mundial, segunda guerra mundial", "Equação 1 grau, equação 2 grau",
            "Biologia, geografia", "Fração, história", "Mapa, mar", "Questão 2024, questão 2025"})
    void doesNotMatchUnrelatedTopicsOrChangeNumbers(String title, String query) {
        assertThat(TextSearch.matches(title, query)).isFalse();
        assertThat(TextSearch.matchesApproximately(title, query)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "123", "12345", "!!!", "😀", "de sobre para", "a o e", "\u00a0"})
    void rejectsQueriesWithoutMeaningfulWords(String query) {
        assertThat(TextSearch.hasMeaningfulText(query)).isFalse();
    }
}
