package com.sbertech.core.dto;

import java.util.List;

public record AuthorCounts(long total, List<Item> items) {
    public record Item(long materialId, String title, long count) {}

    public static AuthorCounts of(List<Item> items) {
        return new AuthorCounts(items.stream().mapToLong(Item::count).sum(), items);
    }
}
