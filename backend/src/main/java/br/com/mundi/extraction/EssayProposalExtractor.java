package br.com.mundi.extraction;

import br.com.mundi.search.SearchResult.Exercise;
import br.com.mundi.search.TextSearch;
import br.com.mundi.source.Source;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Extract a bounded writing assignment with its source texts, never a ready-made essay. */
public final class EssayProposalExtractor {
    private static final String BLOCKS = "h1,h2,h3,h4,h5,h6,p,blockquote,figure,table,ul,ol,img";
    private static final Pattern COMMAND = Pattern.compile(
            "\\b(redija|escreva|produza|elabore|desenvolva)\\b.{0,140}\\b(texto|redacao|carta|artigo|cronica|dissertacao)\\b");
    private static final Pattern SUPPORT = Pattern.compile("^(textos? motivadores|textos? de apoio|coletanea|texto\\s+[ivx0-9]+)(?:\\b.*)?$");
    private static final Pattern PROPOSAL = Pattern.compile("^(proposta de redacao|proposta de producao|tema de redacao)(?:\\b.*)?$");
    private static final Pattern STOP = Pattern.compile(
            "^(redacao[ -]?(modelo|pronta|exemplo)|modelo de redacao|exemplo de redacao|resposta|gabarito|resolucao|"
            + "analise da redacao|comentarios|deixe (um|seu)|dicas|repertorio|como escrever|como fazer|veja tambem|leia tambem|compartilhe).*" );

    public List<Exercise> extract(Document page, Source source, String url, String topic) {
        String lang = page.select("html").attr("lang").toLowerCase(java.util.Locale.ROOT);
        if (!lang.isBlank() && !lang.startsWith("pt")) return List.of();
        var container = page.selectFirst("article .entry-content, article .post-content, article, main");
        var root = (container == null ? page.body() : container).clone();
        root.select("script,style,nav,header,footer,aside,form,button,iframe,[class*=comment],[class*=share],"
                + "[class*=related],[class*=advert],[class*=newsletter]").remove();
        // Outer blocks keep figures, captions and tables together without duplicating nested paragraphs.
        var blocks = root.select(BLOCKS).stream().filter(node -> node.parents().stream()
                .noneMatch(parent -> parent != root && parent.is(BLOCKS))).toList();
        int start = -1, command = -1, stop = blocks.size();
        for (int i = 0; i < blocks.size(); i++) {
            var block = blocks.get(i);
            String text = TextSearch.normalize(block.text());
            if (STOP.matcher(text).matches()) { stop = i; break; }
            if (start < 0 && (SUPPORT.matcher(text).matches() || PROPOSAL.matcher(text).matches())) start = i;
            if (COMMAND.matcher(text).find()) { command = i; break; }
        }
        if (command < 0 || command >= stop) return List.of();
        if (start < 0) start = command;
        if (command - start > 45) return List.of();
        var fragment = new Element("div");
        int supportMarkers = 0, supportContent = 0;
        boolean supportSection = false;
        boolean pendingTheme = TextSearch.normalize(blocks.get(command).text()).matches(".*tema\\s*:$");
        boolean hasTheme = !pendingTheme;
        for (int i = start; i < blocks.size() && i - start < 65; i++) {
            var block = blocks.get(i);
            String text = TextSearch.normalize(block.text());
            if (i > command && STOP.matcher(text).matches()) break;
            if (i > command && PROPOSAL.matcher(text).matches()) break;
            if (i > command && block.is("h1,h2,h3,h4,h5,h6")
                    && !SUPPORT.matcher(text).matches() && !pendingTheme
                    && !text.matches("^(instrucoes|apresente|selecione|organize|relacione|observacoes|orientacoes).*")) break;
            if (i > command && pendingTheme && !text.isBlank()) { pendingTheme = false; hasTheme = true; }
            if (SUPPORT.matcher(text).matches()) {
                supportMarkers++; supportSection = true;
                supportContent += Math.max(0, block.text().length() - 30);
            }
            else if (PROPOSAL.matcher(text).matches() || i == command) supportSection = false;
            else if (supportSection) supportContent += block.text().length() + (block.select("img").isEmpty() ? 0 : 100);
            var copy = block.clone();
            if (copy.is("h1,h2,h3,h4,h5,h6")) {
                copy.tagName("p");
                copy.html("<strong>" + copy.html() + "</strong>");
            }
            fragment.appendChild(copy);
            if (fragment.text().length() > 18000) return List.of();
        }
        String instructions = TextSearch.normalize(blocks.get(command).text());
        boolean needsSources = instructions.matches(".*(textos? (motivadores|de apoio|acima|abaixo)|material de apoio|coletanea).*" );
        if (!hasTheme) return List.of();
        if (needsSources && (supportMarkers == 0 || supportContent < 80)) return List.of();
        String prompt = fragment.text();
        if (prompt.length() < 80 || !matchesTopic(page.title() + " " + prompt, topic)) return List.of();
        var content = ExerciseMarkup.clean(fragment, source, url);
        // A writing assignment must not silently lose an image that belongs to its supporting texts.
        if (!content.issues().isEmpty()) return List.of();
        String id = UUID.nameUUIDFromBytes((url + ":essay-v1:" + content.html()).getBytes(StandardCharsets.UTF_8)).toString();
        return List.of(new Exercise(id, prompt, url, source.name(), page.title(), "essay-v1",
                !fragment.select("img,math,svg").isEmpty(), content.html(), content.issues()));
    }

    public static boolean matchesTopic(String text, String topic) {
        if (TextSearch.matchesApproximately(text, topic)) return true;
        var words = TextSearch.tokens(topic);
        long matches = words.stream().filter(word -> TextSearch.matchesApproximately(text, word)).count();
        return matches >= 2 && matches * 3 >= words.size() * 2;
    }
}
