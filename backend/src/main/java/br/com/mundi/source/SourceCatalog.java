package br.com.mundi.source;

import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class SourceCatalog {
    private final List<Source> sources;

    public SourceCatalog(ObjectMapper mapper, @Value("${mundi.sources}") Resource resource) throws IOException {
        try (var stream = resource.getInputStream()) {
            sources = List.of(mapper.readValue(stream, Source[].class));
        }
    }

    public List<Source> all() {
        return sources;
    }
}
