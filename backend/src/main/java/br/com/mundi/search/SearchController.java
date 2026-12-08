package br.com.mundi.search;

import br.com.mundi.source.SourceCatalog;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SearchController {
    private final SearchService searchService;
    private final SourceCatalog catalog;

    public SearchController(SearchService searchService, SourceCatalog catalog) {
        this.searchService = searchService;
        this.catalog = catalog;
    }

    @PostMapping("/search")
    public SearchResult search(@Valid @RequestBody SearchRequest request) {
        return searchService.search(request);
    }

    @GetMapping("/subjects")
    public List<String> subjects() {
        return catalog.all().stream().map(source -> source.subject()).distinct().sorted().toList();
    }
}
