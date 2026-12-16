package com.sbertech.app.search;

import com.sbertech.core.dto.CatalogSearchPage;
import com.sbertech.core.dto.CatalogSearchPage.Type;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CatalogSearchService {
    private static final int MAX_WINDOW = 10_000;

    private final ElasticsearchCatalogIndex index;
    private final CatalogSearchRepository repository;

    public CatalogSearchPage search(String query, Type type, int page, int size) {
        String text = query.strip();
        if (text.isEmpty() || text.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Длина поискового запроса должна быть от 1 до 200 символов");
        }
        long offset = (long) page * size;
        if (page < 0 || size < 1 || size > 100 || offset >= MAX_WINDOW) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проверьте параметры страницы и размер окна поиска");
        }

        ElasticsearchCatalogIndex.Hits hits;
        try {
            hits = index.search(text, type, (int) offset, Math.min(size, MAX_WINDOW - (int) offset));
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Поиск временно недоступен", ex);
        }

        // PostgreSQL still decides what is public while the index catches up.
        var current = repository.currentItems(hits.items().stream().map(CatalogSearchPage.Item::id).distinct().toList());
        var items = hits.items().stream().filter(current::contains).toList();
        long totalPages = (Math.min(hits.total(), MAX_WINDOW) + size - 1) / size;
        return new CatalogSearchPage(items, page, size, hits.total(), totalPages);
    }
}
