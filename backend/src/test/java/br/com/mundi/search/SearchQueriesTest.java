package br.com.mundi.search;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SearchQueriesTest {
    @Test void createsVariantsForUnregisteredSubjects() {
        assertThat(SearchQueries.forRequest(new SearchRequest("Engenharia naval", "estabilidade hidrostática")))
                .containsExactly("exercícios estabilidade hidrostática Engenharia naval",
                        "questões estabilidade hidrostática", "lista de exercícios estabilidade hidrostática pdf");
    }
}
