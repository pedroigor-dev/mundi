package br.com.mundi.crawl;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class RobotsPolicyTest {
    @Test
    void recognizesCrawlerSpecificRulesAndDelay() {
        var rules = PageFetcher.parseRobots("https://example.com/robots.txt", """
                User-agent: *
                Disallow: /
                User-agent: MundiBot
                Disallow: /private/
                Allow: /private/public$
                Crawl-delay: 2
                """.getBytes(StandardCharsets.UTF_8), "text/plain");
        assertThat(rules.isAllowed("https://example.com/exercises")).isTrue();
        assertThat(rules.isAllowed("https://example.com/private/answers")).isFalse();
        assertThat(rules.isAllowed("https://example.com/private/public")).isTrue();
        assertThat(rules.getCrawlDelay()).isEqualTo(2000);
    }
}
