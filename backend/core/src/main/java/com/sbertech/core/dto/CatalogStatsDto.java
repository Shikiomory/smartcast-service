package com.sbertech.core.dto;

import java.util.List;

public record CatalogStatsDto(
        long total,
        long podcasts,
        long audiobooks,
        List<CategoryStats> categories
) {
    public record CategoryStats(
            Long id,
            String name,
            long count
    ) {}
}