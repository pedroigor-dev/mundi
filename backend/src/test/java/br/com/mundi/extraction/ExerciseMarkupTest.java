package br.com.mundi.extraction;

import br.com.mundi.source.Source;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ExerciseMarkupTest {
    private final Source source = new Source("Test", "example.com", "https://example.com", "Math",
            "article", "h2", "script", "3", null, null, List.of("images.example.com"));

    @Test
    void keepsLazyImagesInlineFormulaAndSuperscriptsInOrder() {
        var fragment = Jsoup.parseBodyFragment("""
                <p>Compare x<sup>2</sup> com <img class="Wirisformula" src="data:image/png;base64,abcd" alt="fração">.</p>
                <figure><img src="https://images.example.com/blur.jpg" data-src="https://images.example.com/full.jpg"></figure>
                <div data-mc-option="a"><p>A) Primeira opção</p></div>
                """).body();
        var result = ExerciseMarkup.clean(fragment, source, "https://example.com/question");
        assertThat(result.html()).contains("<sup>2</sup>", "data:image/png;base64,abcd", "class=\"formula\"", "full.jpg", "class=\"option\"")
                .doesNotContain("blur.jpg", "data-src", "data-mc-option");
        assertThat(result.issues()).isEmpty();
    }

    @Test
    void stripsActiveContentStylesAndUnauthorizedImages() {
        var fragment = Jsoup.parseBodyFragment("""
                <script>alert(1)</script><p style="background:url(file:///etc/passwd)" onclick="alert(1)">Text</p>
                <img src="https://127.0.0.1/private" onerror="alert(1)">
                <svg><image href="file:///secret"/><rect width="10" fill="url(https://evil.org/x)"/></svg>
                """).body();
        var result = ExerciseMarkup.clean(fragment, source, "https://example.com");
        assertThat(result.html()).doesNotContain("script", "onclick", "onerror", "style=", "file:", "127.0.0.1", "evil.org");
        assertThat(result.issues()).hasSize(2);
    }
}
