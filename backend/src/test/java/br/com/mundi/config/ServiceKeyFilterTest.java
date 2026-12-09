package br.com.mundi.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.assertj.core.api.Assertions.*;

class ServiceKeyFilterTest {
    private final String key = "test-only-key-01234567890123456789";

    @Test
    void refusesMissingAndWrongKeysButAllowsHealth() throws Exception {
        var filter = new ServiceKeyFilter(key, true);
        for (String supplied : new String[]{"", "wrong-key"}) {
            var request = new MockHttpServletRequest("POST", "/api/v1/search");
            request.addHeader("X-Mundi-Service-Key", supplied);
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> fail("Must not invoke application"));
            assertThat(response.getStatus()).isEqualTo(401);
        }
        var called = new AtomicBoolean();
        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"),
                new MockHttpServletResponse(), (req, res) -> called.set(true));
        assertThat(called).isTrue();
    }

    @Test
    void acceptsValidKeyAndFailsClosedOnMissingConfiguration() throws Exception {
        assertThatThrownBy(() -> new ServiceKeyFilter("", true)).isInstanceOf(IllegalArgumentException.class);
        var request = new MockHttpServletRequest("POST", "/api/v1/search");
        request.addHeader("X-Mundi-Service-Key", key);
        var called = new AtomicBoolean();
        new ServiceKeyFilter(key, true).doFilter(request, new MockHttpServletResponse(), (req, res) -> called.set(true));
        assertThat(called).isTrue();
    }
}
