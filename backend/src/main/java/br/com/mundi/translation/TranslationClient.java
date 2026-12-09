package br.com.mundi.translation;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Component
public class TranslationClient {
    private final ObjectMapper mapper;
    private final URI endpoint;
    @Value("${MUNDI_SERVICE_KEY:}")
    private String serviceKey = "";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public TranslationClient(ObjectMapper mapper,
            @Value("${mundi.translation-url:http://127.0.0.1:8090}") String url) {
        this.mapper = mapper;
        this.endpoint = URI.create(url + "/translate");
    }

    public List<String> translate(List<String> texts, String direction) {
        if (texts.isEmpty()) return List.of();
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(180))
                    .header("Content-Type", "application/json")
                    .header("X-Mundi-Service-Key", serviceKey)
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(
                            Map.of("texts", texts, "direction", direction)))).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "A tradução não pôde preservar o conteúdo ou está ocupada. O original foi mantido; tente novamente.");
            }
            var values = mapper.readTree(response.body()).path("texts");
            if (!values.isArray() || values.size() != texts.size()) throw new IllegalStateException("Invalid translation response");
            var result = new java.util.ArrayList<String>();
            for (var value : values) {
                if (!value.isString() || value.asString().isBlank()) throw new IllegalStateException("Empty translation");
                result.add(value.asString());
            }
            return List.copyOf(result);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tradução interrompida.", exception);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Serviço de tradução temporariamente indisponível. Tente novamente em instantes. O original foi mantido.", exception);
        }
    }
}
