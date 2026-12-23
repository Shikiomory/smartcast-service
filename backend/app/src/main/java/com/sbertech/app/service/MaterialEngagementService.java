package com.sbertech.app.service;

import com.sbertech.app.repository.MaterialEngagementRepository;
import com.sbertech.core.dto.AuthorCounts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MaterialEngagementService {
    private final MaterialEngagementRepository engagement;
    private final CurrentUserService currentUser;

    @Transactional
    public void recordView(long id, UUID playbackId) {
        requirePublished(id);
        engagement.addView(id, playbackId);
    }

    @Transactional
    public void like(long id, Authentication authentication) {
        requirePublished(id);
        engagement.addLike(id, currentUser.getOrCreate(authentication).getId());
    }

    @Transactional
    public void unlike(long id, Authentication authentication) {
        requirePublished(id);
        engagement.removeLike(id, currentUser.getSubject(authentication));
    }

    @Transactional
    public boolean isLiked(long id, Authentication authentication) {
        requirePublished(id);
        return engagement.hasLike(id, currentUser.getSubject(authentication));
    }

    private void requirePublished(long id) {
        engagement.lockPublished(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Материал не найден"));
    }

    public AuthorCounts views(Authentication authentication) {
        return AuthorCounts.of(engagement.viewsByAuthor(currentUser.getSubject(authentication)));
    }

    public AuthorCounts likes(Authentication authentication) {
        return AuthorCounts.of(engagement.likesByAuthor(currentUser.getSubject(authentication)));
    }
}
