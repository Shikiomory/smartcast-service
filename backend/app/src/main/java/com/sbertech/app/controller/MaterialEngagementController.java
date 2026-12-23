package com.sbertech.app.controller;

import com.sbertech.app.service.MaterialEngagementService;
import com.sbertech.core.dto.AuthorCounts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/rest-api")
@RequiredArgsConstructor
public class MaterialEngagementController {
    private final MaterialEngagementService engagement;

    @PutMapping("/public/materials/{id}/views/{playbackId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordView(@PathVariable long id, @PathVariable UUID playbackId) {
        engagement.recordView(id, playbackId);
    }

    @PutMapping("/user/materials/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void like(@PathVariable long id, Authentication authentication) {
        engagement.like(id, authentication);
    }

    @DeleteMapping("/user/materials/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlike(@PathVariable long id, Authentication authentication) {
        engagement.unlike(id, authentication);
    }

    @GetMapping("/user/materials/{id}/like")
    public LikeStatus getLike(@PathVariable long id, Authentication authentication) {
        return new LikeStatus(engagement.isLiked(id, authentication));
    }

    public record LikeStatus(boolean liked) {}

    @GetMapping("/author/views")
    public AuthorCounts views(Authentication authentication) {
        return engagement.views(authentication);
    }

    @GetMapping("/author/likes")
    public AuthorCounts likes(Authentication authentication) {
        return engagement.likes(authentication);
    }
}
