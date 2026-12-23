package com.sbertech.core.dto;

import java.util.List;

public record AuthorDto(long id, String name) {
    public record Page(long id, String name, String bio, String avatarUrl, String coverUrl,
                       List<MaterialDto> items, int page, int size, long totalElements, int totalPages) {}
}
