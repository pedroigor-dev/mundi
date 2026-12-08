package br.com.mundi.translation;

import br.com.mundi.pdf.ExerciseRegistry;
import br.com.mundi.search.SearchResult.Exercise;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.TextNode;
import org.springframework.stereotype.Service;

@Service
public class TranslationService {
    private final TranslationClient client;
    private final ExerciseRegistry registry;

    public TranslationService(TranslationClient client, ExerciseRegistry registry) {
        this.client = client;
        this.registry = registry;
    }

    public record Result(List<Exercise> items, List<String> labels) { }

    public Result translate(List<String> ids, List<String> labels) {
        var originals = registry.find(ids);
        if (originals.stream().anyMatch(item -> !"pt-BR".equals(item.language()))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Selecione as questões originais para traduzir.");
        }
        var documents = new ArrayList<Document>();
        var nodes = new ArrayList<TextNode>();
        for (var exercise : originals) {
            var document = Jsoup.parseBodyFragment(exercise.contentHtml());
            document.outputSettings().prettyPrint(false);
            documents.add(document);
            document.body().forEachNode(node -> {
                if (node instanceof TextNode text && translatable(text)) nodes.add(text);
            });
        }
        var texts = new ArrayList<String>(labels);
        nodes.forEach(node -> texts.add(node.getWholeText().strip()));
        var translated = client.translate(texts, "pt-en");
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.get(i);
            String original = node.getWholeText();
            // Set text, never HTML: model output cannot introduce markup or scripts.
            node.text((Character.isWhitespace(original.charAt(0)) ? " " : "")
                    + translated.get(labels.size() + i)
                    + (Character.isWhitespace(original.charAt(original.length() - 1)) ? " " : ""));
        }
        var result = new ArrayList<Exercise>();
        for (int i = 0; i < originals.size(); i++) {
            var original = originals.get(i);
            var body = documents.get(i).body();
            String id = UUID.nameUUIDFromBytes((original.id() + ":en-US:argos-1.9-v1")
                    .getBytes(StandardCharsets.UTF_8)).toString();
            result.add(new Exercise(id, body.text(), original.sourceUrl(), original.sourceName(),
                    original.sourceTitle(), original.extractorVersion(), original.requiresImage(), body.html(),
                    original.mediaIssues(), "en-US", original.id()));
        }
        registry.remember(result);
        return new Result(List.copyOf(result), List.copyOf(translated.subList(0, labels.size())));
    }

    static boolean translatable(TextNode node) {
        String text = node.getWholeText().strip();
        if (text.length() < 2 || !text.matches("(?s).*[\\p{L}]{2,}.*")) return false;
        if (text.matches("(?i)^\\(?[a-e]\\)?[.)]?$")) return false;
        for (var parent = node.parent(); parent != null; parent = parent.parent()) {
            if (parent instanceof org.jsoup.nodes.Element element
                    && element.is("math,svg,code,pre,sup,sub,.formula,.katex,.MathJax")) return false;
        }
        return true;
    }
}
