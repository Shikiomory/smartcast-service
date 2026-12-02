
package com.sbertech.core.dto;

import java.util.List;

public record SubtitleDto(
        Long materialId,
        Integer sourceVersion,
        String language,
        String fullText,
        List<Word> words
) {

    public record Word(
            String word,
            Double start,
            Double end,
            Double probability
    ) {
    }
}
