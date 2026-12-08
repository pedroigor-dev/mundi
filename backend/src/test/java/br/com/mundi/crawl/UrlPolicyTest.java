package br.com.mundi.crawl;

import java.net.URI;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlPolicyTest {
    private final UrlPolicy policy = new UrlPolicy();

    @Test
    void onlyAcceptsHttpsOnExactConfiguredHost() {
        assertThat(policy.isAllowed(URI.create("https://example.com/exercises"), "example.com")).isTrue();
        for (String target : new String[]{"http://example.com/", "https://example.com.evil.org/",
                "https://user@example.com/", "https://example.com:8443/", "file:///etc/passwd", "https://example.com/#x"}) {
            assertThat(policy.isAllowed(URI.create(target), "example.com")).as(target).isFalse();
        }
    }

    @Test
    void blocksPrivateAddressesEvenWhenConfigured() {
        assertThatThrownBy(() -> policy.verify(URI.create("https://127.0.0.1/"), "127.0.0.1"))
                .isInstanceOf(IOException.class);
    }

    @Test
    void blocksCarrierNatAndBenchmarkRanges() {
        for (String ip : new String[]{"100.64.0.1", "198.18.0.1", "0.1.2.3", "240.0.0.1"}) {
            assertThatThrownBy(() -> policy.verify(URI.create("https://" + ip + "/"), ip))
                    .isInstanceOf(IOException.class);
        }
    }
}
