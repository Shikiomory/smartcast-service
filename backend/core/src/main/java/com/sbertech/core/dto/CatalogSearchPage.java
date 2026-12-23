package com.sbertech.core.dto;

import java.util.List;

public record CatalogSearchPage(List<Item> items, int page, int size, long totalElements, long totalPages) {
    public enum Type {
        GENRE,
        AUTHOR,
        TITLE,
        TAG
    }

    public record Item(Type type, long id, String name) {}
}