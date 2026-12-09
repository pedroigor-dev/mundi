package br.com.mundi.pdf;

import br.com.mundi.crawl.PageFetcher;
import br.com.mundi.crawl.SourceFailure;
import br.com.mundi.extraction.PdfExerciseExtractor;
import br.com.mundi.search.SearchResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/pdfs")
public class PdfImportController {
    private final PageFetcher fetcher;
    private final PdfExerciseExtractor extractor;
    private final ExerciseRegistry registry;
    private final Semaphore capacity = new Semaphore(1);

    public PdfImportController(PageFetcher fetcher, PdfExerciseExtractor extractor, ExerciseRegistry registry) {
        this.fetcher = fetcher;
        this.extractor = extractor;
        this.registry = registry;
    }

    public record Request(@NotBlank @Size(max=1800) String url,
                          @Size(max=120) String topic, @Min(1) @Max(999) Integer firstQuestion,
                          @Min(1) @Max(10000) Integer firstPage) { }

    @PostMapping("/import")
    public SearchResult importPdf(@Valid @RequestBody Request request) {
        if (!capacity.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Há uma importação em andamento.");
        try {
            URI uri = URI.create(request.url());
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getFragment() != null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o link HTTPS direto do PDF, sem #page.");
            byte[] bytes = fetcher.fetchPdf(uri);
            String topic = request.topic() == null ? "" : request.topic().strip();
            int firstQuestion = request.firstQuestion() == null ? 1 : request.firstQuestion();
            long deadline = System.nanoTime() + Duration.ofSeconds(40).toNanos();
            var result = request.firstPage() == null
                    ? extractor.extract(bytes, uri.toString(), "Prova em PDF", topic, firstQuestion, deadline)
                    : extractor.extractWindow(bytes, uri.toString(), "Prova em PDF", topic, firstQuestion,
                            request.firstPage(), 2, deadline);
            registry.remember(result.items());
            return new SearchResult(result.items(), result.warnings(), 1, Instant.now(), List.of(), "");
        } catch (javax.net.ssl.SSLException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "A conexão HTTPS com a fonte falhou. Tente novamente; a validação do certificado é obrigatória.");
        } catch (java.net.SocketTimeoutException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "A fonte demorou para responder. Tente novamente.");
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, SourceFailure.describe(exception));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Link do PDF inválido.");
        } finally { capacity.release(); }
    }
}
