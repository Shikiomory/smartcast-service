package com.sbertech.app.search;

import com.sbertech.core.dto.CatalogSearchPage.Item;
import com.sbertech.core.dto.CatalogSearchPage.Type;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CatalogSearchServiceTest {
    private final ElasticsearchCatalogIndex index = mock(ElasticsearchCatalogIndex.class);
    private final CatalogSearchRepository repository = mock(CatalogSearchRepository.class);
    private final CatalogSearchService service = new CatalogSearchService(index, repository);

    @Test
    void filtersOutUnpublishedHitsWhileKeepingIndexOrder() {
        var unpublished = new Item(Type.TITLE, 3, "История музыки");
        var author = new Item(Type.AUTHOR, 2, "История звука");
        var genre = new Item(Type.GENRE, 1, "История");
        when(index.search("Истор", null, 0, 20))
                .thenReturn(new ElasticsearchCatalogIndex.Hits(List.of(unpublished, author, genre), 3));
        when(repository.currentItems(List.of(3L, 2L, 1L))).thenReturn(Set.of(genre, author));

        assertThat(service.search("  Истор  ", null, 0, 20).items()).containsExactly(author, genre);
    }

    @Test
    void capsTheLastPageAtTheEndOfTheElasticsearchWindow() {
        when(index.search("Истор", Type.TITLE, 9999, 1))
                .thenReturn(new ElasticsearchCatalogIndex.Hits(List.of(), 10_400));
        when(repository.currentItems(List.of())).thenReturn(Set.of());

        var page = service.search("Истор", Type.TITLE, 101, 99);

        assertThat(page.totalElements()).isEqualTo(10_400);
        assertThat(page.totalPages()).isEqualTo(102);
        verify(index).search("Истор", Type.TITLE, 9999, 1);
    }
}
