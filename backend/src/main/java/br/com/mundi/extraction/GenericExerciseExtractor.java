package br.com.mundi.extraction;

import br.com.mundi.search.SearchResult.Exercise;
import br.com.mundi.search.TextSearch;
import br.com.mundi.source.Source;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/** Conservative fallback for unfamiliar Portuguese pages with explicitly numbered questions. */
@Component
public class GenericExerciseExtractor {
    private static final String ANSWERS = "[class*=resposta], [class*=resolucao], [class*=gabarito], "
            + "[class*=solution], [class*=answer], details, nav, header, footer, aside, script, style, form";

    public List<Exercise> extract(Document page, Source source, String url) {
        String lang = page.select("html").attr("lang").toLowerCase(java.util.Locale.ROOT);
        if (!lang.isBlank() && !lang.startsWith("pt")) return List.of();
        var root = page.body().clone();
        // Keep a boundary where answer containers were removed, so following explanations cannot
        // accidentally be joined to the preceding question.
        root.select(ANSWERS).forEach(node -> node.replaceWith(new Element("div").attr("data-answer-boundary", "true")));
        var result = new ArrayList<Exercise>();
        long numberedHeadings = root.select("h2,h3,h4").stream()
                .filter(node -> node.text().matches("^\\d{1,3}[.)]\\s+.{8,}")).count();
        for (var marker : root.select("h1,h2,h3,h4,p")) {
            String normalized = TextSearch.normalize(marker.text());
            boolean numeric = numberedHeadings >= 2 && marker.is("h2,h3,h4")
                    && normalized.matches("^\\d{1,3}[.)]\\s+.{8,}");
            if (!numeric && !normalized.matches("^(questao|exercicio|pergunta)\\s+\\d+[\\s.:)–—-]?.*")) continue;
            if (marker.text().length() > 500) continue;
            var fragment = new Element("div");
            // A numbered paragraph can contain the question itself, unlike a short heading.
            if (numeric || marker.text().length() > 30) {
                fragment.appendChild(marker.clone());
            }
            for (Element sibling = marker.nextElementSibling(); sibling != null; sibling = sibling.nextElementSibling()) {
                String text = TextSearch.normalize(sibling.text());
                if (sibling.hasAttr("data-answer-boundary") || sibling.is("h1,h2,h3,h4,h5,h6") || text.matches("^(questao|exercicio)\\s+\\d+.*")
                        || text.matches("^(resposta|resolucao|gabarito|solucao|ver resposta|comentario).*")) break;
                fragment.appendChild(sibling.clone());
                if (fragment.text().length() > 4000) break;
            }
            String prompt = fragment.text();
            if (prompt.length() < 30 || prompt.length() > 4000) continue;
            if (TextSearch.normalize(prompt).matches(".*\\b(resposta correta|solucao do exercicio|respostas do exercicio|gabarito)\\b.*")) continue;
            // Avoid treating link directories, answer-only pages and ordinary articles as exercises.
            boolean structuredOptions = numeric && fragment.select("ul > li, ol > li").size() >= 2;
            if (!(structuredOptions || prompt.contains("?") || TextSearch.normalize(prompt).matches(
                    ".*\\b(assinale|calcule|determine|escreva|crie|explique|identifique|resolva|considere|analise|qual|quais|faca|complete)\\b.*"))) continue;
            var content = ExerciseMarkup.clean(fragment, source, url);
            String id = UUID.nameUUIDFromBytes((url + content.html()).getBytes(StandardCharsets.UTF_8)).toString();
            if (result.stream().anyMatch(item -> item.id().equals(id))) continue;
            result.add(new Exercise(id, prompt, url, source.name(), page.title(), "generic-pt-v1",
                    !fragment.select("img,math,svg").isEmpty(), content.html(), content.issues()));
            if (result.size() == 10) break;
        }
        return List.copyOf(result);
    }
}
