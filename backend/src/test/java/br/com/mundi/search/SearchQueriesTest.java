package br.com.mundi.search;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SearchQueriesTest {
    @Test void keepsWritingIntentInEveryQueryForAnyTopic() {
        var queries = SearchQueries.forRequest(new SearchRequest("Redação", "Meio ambiente e sustentabilidade"));
        assertThat(queries).hasSize(3).allMatch(q -> q.contains("redação") || q.contains("redija"));
        assertThat(queries).noneMatch(q -> q.startsWith("exercícios") || q.startsWith("questões"));
        assertThat(SearchQueries.isEssay(new SearchRequest("Produção textual", "Inclusão digital"))).isTrue();
        assertThat(SearchQueries.isEssay(new SearchRequest("Geografia", "Sustentabilidade"))).isFalse();
    }
    @Test void createsVariantsForUnregisteredSubjects() {
        assertThat(SearchQueries.forRequest(new SearchRequest("Engenharia naval", "estabilidade hidrostática")))
                .containsExactly("exercícios estabilidade hidrostática Engenharia naval",
                        "questões estabilidade hidrostática", "lista de exercícios estabilidade hidrostática pdf");
    }
}
