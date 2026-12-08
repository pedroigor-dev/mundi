package br.com.mundi.search;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class DiscoveryHintsTest {
    @Test void acceptsAnySubjectWithoutInventingASeed() {
        var plan = DiscoveryHints.plan(new SearchRequest("Engenharia naval", "estabilidade de embarcações"));
        assertThat(plan.topic()).isEqualTo("estabilidade de embarcações");
        assertThat(plan.seeds()).isEmpty();
    }

    @Test void normalizesRequestedCasesAndNeverConfusesProgrammingWithAlgebra() {
        assertThat(DiscoveryHints.plan(new SearchRequest("Matemática", "Calculo de duas variaveis")).seeds()).hasSize(1);
        assertThat(DiscoveryHints.plan(new SearchRequest("Matemática", "Matriz e vetores")).seeds()).hasSize(2);
        assertThat(DiscoveryHints.plan(new SearchRequest("Programação", "Matriz e vetores")).seeds()).isEmpty();
        assertThat(DiscoveryHints.plan(new SearchRequest("Redação", "ormas da ABNT")).topic()).isEqualTo("normas ABNT");
        assertThat(DiscoveryHints.plan(new SearchRequest("Redação", "normas ABNT de telecomunicações")).seeds()).isEmpty();
    }
}
