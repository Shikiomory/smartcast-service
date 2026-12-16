package com.sbertech.core.dto;

import java.time.Instant;

public record ListeningHistoryItemDto(MaterialDto material, long positionMs, Instant lastListenedAt) {
}
