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
    void emptyLazySourceFallsBackToOriginalImage() {
        var fragment = Jsoup.parseBodyFragment("<img data-src='' src='/valid.png'>").body();
        var result = ExerciseMarkup.clean(fragment, source, "https://example.com/question");
        assertThat(result.html()).contains("https://example.com/valid.png");
        assertThat(result.issues()).isEmpty();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "", "javascript:alert(1)", "file:///secret", "http://example.com/a.png",
            "https://example.com.evil.org/a.png", "https://user@example.com/a.png",
            "https://example.com:8443/a.png", "data:image/svg+xml;base64,aaaa", "https://[broken"
    })
    void refusesUnsafeOrMissingImageAddresses(String src) {
        var fragment = Jsoup.parseBodyFragment("<p>Text</p>").body();
        fragment.appendElement("img").attr("src", src);
        var result = ExerciseMarkup.clean(fragment, source, "https://example.com/question");
        assertThat(result.html()).doesNotContain("<img");
        assertThat(result.issues()).hasSize(1);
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
