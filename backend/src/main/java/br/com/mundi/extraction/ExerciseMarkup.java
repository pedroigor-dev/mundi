package br.com.mundi.extraction;

import br.com.mundi.source.Source;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

/** A deliberately small document vocabulary; no remote scripts, styles or event handlers. */
public final class ExerciseMarkup {
    private ExerciseMarkup() {
    }

    public record Content(String html, List<String> issues) {
    }

    public static Content clean(Element fragment, Source source, String pageUrl) {
        List<String> issues = new ArrayList<>();
        if (!fragment.select("svg image, svg use, svg foreignObject").isEmpty()) {
            issues.add("Esta figura SVG usa recursos que ainda não podem ser incorporados ao PDF.");
        }
        fragment.select("script,style,iframe,object,embed,form,button,input,link,meta").remove();
        for (var option : fragment.select("[data-mc-option]")) {
            option.attr("class", "option");
        }
        for (var image : fragment.select("img")) {
            boolean formula = image.hasClass("Wirisformula") || "math".equals(image.attr("role"));
            String src = image.attr("data-src").isBlank() ? image.attr("src") : image.attr("data-src");
            try {
                if (src.isBlank()) {
                    throw new IllegalArgumentException("Imagem sem endereço");
                }
                if (src.startsWith("data:image/png;base64,") || src.startsWith("data:image/jpeg;base64,")) {
                    if (src.length() > 700_000) {
                        throw new IllegalArgumentException("Imagem muito grande");
                    }
                } else {
                    URI uri = URI.create(pageUrl).resolve(src);
                    if (!"https".equals(uri.getScheme()) || uri.getUserInfo() != null
                            || (uri.getPort() != -1 && uri.getPort() != 443)
                            || (!source.host().equals(uri.getHost()) && !source.mediaHosts().contains(uri.getHost()))) {
                        throw new IllegalArgumentException("Origem de imagem não autorizada");
                    }
                    src = uri.toString();
                }
                image.attr("src", src).attr("class", formula ? "formula" : "illustration");
            } catch (IllegalArgumentException exception) {
                issues.add("Uma imagem da questão não pôde ser preservada. Confira a fonte.");
                image.replaceWith(new Element("span").text("[Imagem indisponível]"));
            }
        }

        var allowed = new Safelist()
                .addTags("p", "br", "div", "span", "strong", "b", "em", "i", "u", "sub", "sup", "ol", "ul", "li", "pre", "code",
                        "table", "tbody", "thead", "tr", "td", "th", "figure", "figcaption", "blockquote", "img",
                        "math", "mrow", "mi", "mn", "mo", "mfrac", "msup", "msub", "msubsup", "msqrt", "mroot",
                        "mfenced", "mtable", "mtr", "mtd", "mtext", "mspace", "mover", "munder", "munderover",
                        "semantics", "annotation", "svg", "g", "path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "text", "tspan")
                .addAttributes("img", "src", "alt", "class")
                .addProtocols("img", "src", "https", "data")
                .addAttributes("div", "class")
                .addAttributes("td", "colspan", "rowspan").addAttributes("th", "colspan", "rowspan")
                .addAttributes("math", "xmlns", "display")
                .addAttributes("mfenced", "open", "close", "separators")
                .addAttributes("annotation", "encoding")
                .addAttributes("svg", "xmlns", "viewBox", "viewbox", "width", "height");
        for (String tag : List.of("g", "path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "text", "tspan")) {
            allowed.addAttributes(tag, "d", "x", "y", "x1", "x2", "y1", "y2", "cx", "cy", "r", "rx", "ry",
                    "width", "height", "points", "transform", "fill", "stroke", "stroke-width", "font-size", "text-anchor");
        }
        for (String tag : List.of("mi", "mn", "mo", "mrow", "mtext", "mtable", "mtd")) {
            allowed.addAttributes(tag, "mathvariant", "columnalign", "rowalign", "stretchy");
        }
        var html = Jsoup.clean(fragment.html(), pageUrl, allowed,
                new org.jsoup.nodes.Document.OutputSettings().prettyPrint(false));
        // SVG paint values must not reference external documents or CSS resources.
        var safe = Jsoup.parseBodyFragment(html);
        for (var node : safe.select("[fill],[stroke]")) {
            for (String attribute : List.of("fill", "stroke")) {
                if (node.attr(attribute).toLowerCase(java.util.Locale.ROOT).contains("url(")) {
                    node.removeAttr(attribute);
                }
            }
        }
        return new Content(safe.body().html(), List.copyOf(issues));
    }
}
