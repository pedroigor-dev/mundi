package br.com.mundi.pdf;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamService {
    private final ExerciseRegistry registry;
    private final ExamAssets assets;
    private final ExamPdfRenderer renderer;
    private final Semaphore capacity = new Semaphore(1);

    public ExamService(ExerciseRegistry registry, ExamAssets assets, ExamPdfRenderer renderer) {
        this.registry = registry;
        this.assets = assets;
        this.renderer = renderer;
    }

    public byte[] export(ExamRequest request) {
        if (new HashSet<>(request.exerciseIds()).size() != request.exerciseIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista contém questões repetidas.");
        }
        var exercises = registry.find(request.exerciseIds());
        if (exercises.stream().anyMatch(item -> !request.language().equals(item.language()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aguarde a tradução das questões antes de exportar neste idioma.");
        }
        if (!capacity.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Há um PDF em preparação. Tente novamente em instantes.");
        }
        try {
            long deadline = System.nanoTime() + Duration.ofSeconds(80).toNanos();
            var questions = new ArrayList<ExamPdfRenderer.Question>();
            for (int i = 0; i < exercises.size(); i++) {
                var exercise = exercises.get(i);
                try {
                    questions.add(new ExamPdfRenderer.Question(exercise, assets.embed(exercise, deadline)));
                } catch (IOException exception) {
                    throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                            "Não foi possível preservar uma imagem ou fórmula da questão " + (i + 1)
                                    + ". Tente novamente ou remova essa questão. Nenhum PDF incompleto foi gerado.", exception);
                }
            }
            return renderer.render(request, questions);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível gerar o PDF. Tente novamente.", exception);
        } finally {
            capacity.release();
        }
    }
}
