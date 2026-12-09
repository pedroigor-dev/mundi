package br.com.mundi.search;

import java.util.ArrayList;
import java.util.List;

/** Query variants depend on the input, not on a list of supported school subjects. */
final class SearchQueries {
    private SearchQueries() { }

    static List<String> forRequest(SearchRequest request) {
        var queries = new ArrayList<String>();
        String topic = request.topic().strip();
        if (isEssay(request)) return List.of("proposta de redação " + topic,
                "redação " + topic + " textos motivadores", topic + " redija texto proposta");
        String subject = TextSearch.matches(topic, request.subject()) ? "" : " " + request.subject();
        queries.add("exercícios " + topic + subject);
        queries.add("questões " + topic);
        queries.add("lista de exercícios " + topic + " pdf");
        return queries.stream().distinct().limit(3).toList();
    }

    static boolean isEssay(SearchRequest request) {
        String subject = TextSearch.normalize(request.subject());
        return subject.matches(".*\\b(redacao|producao textual|producao de texto|escrita argumentativa)\\b.*");
    }
}
