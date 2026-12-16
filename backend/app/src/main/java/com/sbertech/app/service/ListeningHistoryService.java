package com.sbertech.app.service;

import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.ListeningProgressRepository;
import com.sbertech.core.dto.ListeningHistoryItemDto;
import com.sbertech.core.dto.ProgressDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ListeningHistoryService {
    private final ListeningProgressRepository progressRepository;
    private final AudioContentRepository materials;
    private final CurrentUserService currentUser;
    private final MaterialMapper mapper;

    @Transactional(readOnly = true)
    public List<ListeningHistoryItemDto> getHistory(Authentication authentication) {
        String subject = currentUser.getSubject(authentication);
        return progressRepository.findHistory(subject, ContentStatus.PUBLISHED).stream()
                .map(progress -> new ListeningHistoryItemDto(
                        mapper.toDto(progress.getMaterial()),
                        clampPosition(progress.getMaterial(), progress.getPositionMs()),
                        progress.getLastListenedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProgressDto getProgress(Long id, Authentication authentication) {
        String subject = currentUser.getSubject(authentication);
        AudioContent material = requirePlayable(id);
        return progressRepository.findByUser_KeycloakIdAndMaterial_IdAndSourceVersion(
                        subject, id, material.getMediaVersion())
                .map(progress -> new ProgressDto(id, clampPosition(material, progress.getPositionMs()),
                        progress.getLastListenedAt()))
                .orElseGet(() -> new ProgressDto(id, 0, null));
    }

    @Transactional
    public void saveProgress(Long id, Long positionMs, Authentication authentication) {
        if (positionMs == null || positionMs < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Позиция прослушивания должна быть неотрицательной");
        }

        AudioContent material = requirePlayable(id);
        Long userId = currentUser.getOrCreate(authentication).getId();
        progressRepository.upsert(userId, id, material.getMediaVersion(), clampPosition(material, positionMs));
    }

    private AudioContent requirePlayable(Long id) {
        return materials.findById(id)
                .filter(material -> material.getStatus() == ContentStatus.PUBLISHED)
                .filter(material -> material.getSourceAudio() != null || material.getStreamAudio() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Аудиоматериал не найден"));
    }

    private long clampPosition(AudioContent material, long positionMs) {
        Long durationMs = material.getDurationMs();
        return durationMs != null && durationMs > 0 ? Math.min(positionMs, durationMs) : positionMs;
    }
}
