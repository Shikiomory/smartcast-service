package com.sbertech.core.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
public class MaterialDto {
    private Long id;
    private String title;
    private String description;
    private String type;
    private String status;
    private Long authorId;
    private String authorName;
    private Long categoryId;
    private String categoryName;
    private String coverUrl;
    private Long durationMs;
    private long viewCount;
    private long likeCount;
    private Instant linksExpireAt;
    private List<String> tags;
}