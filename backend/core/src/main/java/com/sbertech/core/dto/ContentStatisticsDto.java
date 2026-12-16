package com.sbertech.core.dto;

public record ContentStatisticsDto(
        long materialsTotal,
        long publishedMaterials,
        long pendingMaterials,
        long rejectedMaterials,
        long hiddenMaterials,
        long audioFiles,
        long coverFiles,
        long uploadedBytes
) {}
