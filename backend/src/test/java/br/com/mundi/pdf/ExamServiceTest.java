package br.com.mundi.pdf;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ExamServiceTest {
    @Test
    void refusesIncompletePdfWhenImageFails() throws Exception {
        var registry = new ExerciseRegistry();
        var item = ExamPdfTest.exercise("item", "<img src='https://example.com/a.png'>");
        registry.remember(List.of(item));
        var assets = mock(ExamAssets.class);
        var renderer = mock(ExamPdfRenderer.class);
        when(assets.embed(eq(item), anyLong())).thenThrow(new IOException("Image timeout"));
        var service = new ExamService(registry, assets, renderer);
        assertThatThrownBy(() -> service.export(new ExamRequest("Matemática", "Frações", List.of("item"))))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("422");
        verifyNoInteractions(renderer);
    }
}
