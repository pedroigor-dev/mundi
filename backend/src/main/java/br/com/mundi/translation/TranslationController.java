package br.com.mundi.translation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/translations")
public class TranslationController {
    private static final java.util.Map<String, String> SUBJECTS = java.util.Map.ofEntries(
            java.util.Map.entry("science", "Ciências"), java.util.Map.entry("sciences", "Ciências"),
            java.util.Map.entry("mathematics", "Matemática"), java.util.Map.entry("math", "Matemática"),
            java.util.Map.entry("portuguese", "Português"), java.util.Map.entry("biology", "Biologia"),
            java.util.Map.entry("history", "História"), java.util.Map.entry("geography", "Geografia"),
            java.util.Map.entry("physics", "Física"), java.util.Map.entry("chemistry", "Química"),
            java.util.Map.entry("literature", "Literatura"), java.util.Map.entry("writing", "Redação"),
            java.util.Map.entry("english", "Inglês"), java.util.Map.entry("sociology", "Sociologia"),
            java.util.Map.entry("philosophy", "Filosofia"), java.util.Map.entry("python", "Python"),
            java.util.Map.entry("programming", "Programação"), java.util.Map.entry("law", "Direito"),
            java.util.Map.entry("constitutional law", "Direito Constitucional"));
    private final TranslationService service;
    private final TranslationClient client;

    public TranslationController(TranslationService service, TranslationClient client) {
        this.service = service;
        this.client = client;
    }

    public record Request(@NotNull @Size(max = 20) List<@NotBlank @Size(max = 36) String> exerciseIds,
                          @NotNull @Size(max = 30) List<@NotBlank @Size(max = 500) String> labels) { }
    public record Query(@NotBlank @Size(max = 80) String subject,
                        @NotBlank @Size(min = 2, max = 120) String topic) { }

    @PostMapping
    public TranslationService.Result translate(@Valid @RequestBody Request request) {
        return service.translate(request.exerciseIds(), request.labels());
    }

    @PostMapping("/query")
    public Query query(@Valid @RequestBody Query request) {
        String knownSubject = SUBJECTS.get(request.subject().strip().toLowerCase(java.util.Locale.ROOT));
        if (knownSubject != null) {
            return new Query(knownSubject, client.translate(List.of(request.topic()), "en-pt").getFirst());
        }
        var translated = client.translate(List.of(request.subject(), request.topic()), "en-pt");
        return new Query(translated.get(0), translated.get(1));
    }
}
