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

@Component
public class ExerciseExtractor {
    public List<Exercise> extract(Document document, Source source, String url) {
        var root = document.selectFirst(source.contentSelector());
        if (root == null) {
            return List.of();
        }
        root = root.clone();
        // Some publishers use buttons for answer choices. Preserve the text, not the controls.
        root.select(".questao-opcao-btn").tagName("div");
        root.select(source.removeSelector()).remove();
        if (source.discovery() != null && source.discovery().optionListSelector() != null) {
            for (var options : root.select(source.discovery().optionListSelector())) {
                int index = 0;
                for (var option : options.children()) {
                    if (!option.tagName().equals("li")) continue;
                    if (!option.text().matches("^[A-Z][).].*")) {
                        option.prependChild(new Element("b").text((char) ('A' + index) + ") "));
                    }
                    option.tagName("div").attr("data-mc-option", "true");
                    index++;
                }
                options.tagName("div");
            }
        }
        List<Exercise> exercises = new ArrayList<>();
        for (var heading : root.select(source.headingSelector())) {
            if (!TextSearch.normalize(heading.text()).matches("^(questao|exercicio)\\s+\\d+.*")) {
                continue;
            }
            List<String> paragraphs = new ArrayList<>();
            Element fragment = new Element("div");
            boolean requiresImage = false;
            for (Element sibling = heading.nextElementSibling(); sibling != null; sibling = sibling.nextElementSibling()) {
                if (sibling.is("h1,h2,h3,h4,h5,h6") || matches(sibling, source.stopBeforeSelector())) {
                    break;
                }
                var text = sibling.text();
                var normalized = TextSearch.normalize(text);
                if (normalized.startsWith("ver resposta") || normalized.startsWith("resposta")
                        || normalized.startsWith("resolucao") || normalized.startsWith("gabarito")) {
                    break;
                }
                requiresImage |= !sibling.select("img, svg, math").isEmpty();
                fragment.appendChild(sibling.clone());
                if (!text.isBlank()) {
                    paragraphs.add(text);
                }
                if (matches(sibling, source.stopAfterSelector())) {
                    break;
                }
            }
            var prompt = String.join("\n", paragraphs);
            if (prompt.length() < 20 || prompt.length() > 4000) {
                continue;
            }
            var content = ExerciseMarkup.clean(fragment, source, url);
            var id = UUID.nameUUIDFromBytes((url + "#" + heading.text() + content.html()).getBytes(StandardCharsets.UTF_8)).toString();
            exercises.add(new Exercise(id, prompt, url, source.name(), document.title(), source.version(), requiresImage,
                    content.html(), content.issues()));
            if (exercises.size() == 15) {
                break;
            }
        }
        return List.copyOf(exercises);
    }

    private boolean matches(Element element, String selector) {
        return selector != null && !selector.isBlank() && element.is(selector);
    }
}
