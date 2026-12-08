package br.com.mundi.pdf;

import br.com.mundi.search.SearchResult.Exercise;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ExerciseRegistry {
    private final Cache<String, Exercise> exercises = Caffeine.newBuilder()
            .maximumWeight(32_000_000).weigher((String key, Exercise value) -> value.contentHtml().length() * 2 + 1024)
            .expireAfterWrite(Duration.ofMinutes(30)).build();

    public void remember(List<Exercise> items) {
        items.forEach(item -> exercises.put(item.id(), item));
    }

    public List<Exercise> find(List<String> ids) {
        return ids.stream().map(id -> {
            var exercise = exercises.getIfPresent(id);
            if (exercise == null) {
                throw new ResponseStatusException(HttpStatus.GONE, "A lista expirou. Faça a busca novamente antes de baixar o PDF.");
            }
            return exercise;
        }).toList();
    }
}
