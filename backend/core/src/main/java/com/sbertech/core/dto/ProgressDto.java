package com.sbertech.core.dto;

import java.time.Instant;

public record ProgressDto(Long materialId, long positionMs, Instant lastListenedAt) {
}
