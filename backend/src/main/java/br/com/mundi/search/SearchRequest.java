package br.com.mundi.search;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SearchRequest(
        @NotBlank @Size(max = 80) String subject,
        @NotBlank @Size(min = 2, max = 120) String topic) {
}
