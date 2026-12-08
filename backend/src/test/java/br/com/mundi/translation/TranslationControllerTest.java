package br.com.mundi.translation;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TranslationControllerTest {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"Law,Direito", "Python,Python", "Programming,Programação"})
    void translatesNewSubjectNamesWithoutChangingTheirMeaning(String english, String portuguese) {
        var client = mock(TranslationClient.class);
        when(client.translate(List.of("topic"), "en-pt")).thenReturn(List.of("assunto"));
        var controller = new TranslationController(mock(TranslationService.class), client);
        assertThat(controller.query(new TranslationController.Query(english, "topic")).subject()).isEqualTo(portuguese);
    }
    @Test
    void usesCanonicalSubjectNamesInsteadOfMachineTranslation() {
        var client = mock(TranslationClient.class);
        when(client.translate(List.of("solar system"), "en-pt")).thenReturn(List.of("Sistema solar"));
        var controller = new TranslationController(mock(TranslationService.class), client);
        var query = controller.query(new TranslationController.Query("Science", "solar system"));
        assertThat(query.subject()).isEqualTo("Ciências");
        assertThat(query.topic()).isEqualTo("Sistema solar");
        verify(client).translate(List.of("solar system"), "en-pt");
        verifyNoMoreInteractions(client);
    }
}
