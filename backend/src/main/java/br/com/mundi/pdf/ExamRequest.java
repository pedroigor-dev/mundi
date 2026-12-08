package br.com.mundi.pdf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ExamRequest(@NotBlank @Size(max = 80) String subject,
                          @NotBlank @Size(max = 120) String topic,
                          @NotEmpty @Size(max = 20) List<@NotBlank @Size(max = 36) String> exerciseIds,
                          @jakarta.validation.constraints.Pattern(regexp = "pt-BR|en-US") String language) {
    public ExamRequest(String subject, String topic, List<String> exerciseIds) {
        this(subject, topic, exerciseIds, "pt-BR");
    }

    public ExamRequest {
        language = language == null ? "pt-BR" : language;
    }
}
