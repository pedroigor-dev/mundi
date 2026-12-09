package br.com.mundi.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Protects the API when the hosting plan cannot provide private networking. */
@Component
public class ServiceKeyFilter extends OncePerRequestFilter {
    private final byte[] key;

    public ServiceKeyFilter(@Value("${MUNDI_SERVICE_KEY:}") String key,
                            @Value("${MUNDI_REQUIRE_SERVICE_KEY:false}") boolean required) {
        if (required && key.length() < 32) {
            throw new IllegalArgumentException("A service key of at least 32 characters is required");
        }
        this.key = key.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        // Only readiness is public. Avoid path-normalization bypasses on API routes.
        if (key.length != 0 && !"/actuator/health".equals(request.getRequestURI())) {
            String supplied = request.getHeader("X-Mundi-Service-Key");
            if (supplied == null || !MessageDigest.isEqual(key, supplied.getBytes(StandardCharsets.UTF_8))) {
                response.setStatus(401);
                response.setContentType("application/json");
                response.getWriter().write("{\"detail\":\"Unauthorized\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
