package br.com.mundi.pdf;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ExamServiceTest {
    @Test
    void refusesToLabelPortugueseQuestionsAsEnglish() {
        var registry = new ExerciseRegistry();
        registry.remember(List.of(ExamPdfTest.exercise("original", "<p>Texto original</p>")));
        var assets = mock(ExamAssets.class);
        var renderer = mock(ExamPdfRenderer.class);
        var service = new ExamService(registry, assets, renderer);
        assertThatThrownBy(() -> service.export(new ExamRequest("Science", "Solar system", List.of("original"), "en-US")))
                .hasMessageContaining("400");
        verifyNoInteractions(assets, renderer);
    }

    @Test
    void preservesSelectionOrderAndRecoversAfterRendererFailure() throws Exception {
        var registry = new ExerciseRegistry();
        var first = ExamPdfTest.exercise("first", "<p>First question</p>");
        var second = ExamPdfTest.exercise("second", "<p>Second question</p>");
        registry.remember(List.of(first, second));
        var assets = mock(ExamAssets.class);
        when(assets.embed(any(), anyLong())).thenReturn("<p>Question</p>");
        var renderer = mock(ExamPdfRenderer.class);
        when(renderer.render(any(), anyList())).thenThrow(new IOException("Renderer failed")).thenReturn(new byte[]{1});
        var service = new ExamService(registry, assets, renderer);
        var request = new ExamRequest("Matemática", "Frações", List.of("second", "first"));
        assertThatThrownBy(() -> service.export(request)).hasMessageContaining("500");
        org.assertj.core.api.Assertions.assertThat(service.export(request)).containsExactly((byte) 1);
        verify(renderer, times(2)).render(eq(request), argThat(questions -> questions.get(0).exercise().id().equals("second")
                && questions.get(1).exercise().id().equals("first")));
    }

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
