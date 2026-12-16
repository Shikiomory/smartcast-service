package com.sbertech.app.service;

import com.sbertech.app.entity.AppUser;
import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.entity.ListeningProgress;
import com.sbertech.app.entity.MediaAsset;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.ListeningProgressRepository;
import com.sbertech.core.dto.MaterialDto;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ListeningHistoryServiceTest {
    private final ListeningProgressRepository progress = mock(ListeningProgressRepository.class);
    private final AudioContentRepository materials = mock(AudioContentRepository.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final MaterialMapper mapper = mock(MaterialMapper.class);
    private final Authentication authentication = mock(Authentication.class);
    private final ListeningHistoryService service =
            new ListeningHistoryService(progress, materials, currentUser, mapper);

    @Test
    void firstListenCreatesProgressForAuthenticatedUserAndClampsToDuration() {
        AudioContent material = publishedMaterial();
        AppUser owner = new AppUser();
        owner.setId(7L);
        when(materials.findById(42L)).thenReturn(Optional.of(material));
        when(currentUser.getOrCreate(authentication)).thenReturn(owner);

        service.saveProgress(42L, 150_000L, authentication);

        verify(progress).upsert(7L, 42L, 1, 120_000L);
    }

    @Test
    void negativeAndMissingPositionsAreRejectedBeforeAnyWrite() {
        for (Long position : new Long[]{null, -1L}) {
            assertThat(assertThrows(ResponseStatusException.class,
                    () -> service.saveProgress(42L, position, authentication)).getStatusCode())
                    .isEqualTo(HttpStatus.BAD_REQUEST);
        }
        verifyNoInteractions(progress, currentUser, materials);
    }

    @Test
    void hiddenMaterialCannotBeSavedOrResumed() {
        AudioContent material = publishedMaterial();
        material.setStatus(ContentStatus.HIDDEN);
        when(materials.findById(42L)).thenReturn(Optional.of(material));

        assertThat(assertThrows(ResponseStatusException.class,
                () -> service.saveProgress(42L, 100L, authentication)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(assertThrows(ResponseStatusException.class,
                () -> service.getProgress(42L, authentication)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(progress);
    }

    @Test
    void resumeUsesOnlyCurrentUserAndCurrentAudioVersion() {
        AudioContent material = publishedMaterial();
        when(materials.findById(42L)).thenReturn(Optional.of(material));
        when(currentUser.getSubject(authentication)).thenReturn("listener");
        when(progress.findByUser_KeycloakIdAndMaterial_IdAndSourceVersion("listener", 42L, 1))
                .thenReturn(Optional.empty());

        var initial = service.getProgress(42L, authentication);
        assertThat(initial.positionMs()).isZero();
        assertThat(initial.lastListenedAt()).isNull();

        ListeningProgress saved = savedProgress(material);
        when(progress.findByUser_KeycloakIdAndMaterial_IdAndSourceVersion("listener", 42L, 1))
                .thenReturn(Optional.of(saved));

        var resumed = service.getProgress(42L, authentication);
        assertThat(resumed.positionMs()).isEqualTo(25_000L);
        assertThat(resumed.lastListenedAt()).isEqualTo(saved.getLastListenedAt());
    }

    @Test
    void historyUsesCurrentUserAndPublishedMaterialsOnly() {
        AudioContent material = publishedMaterial();
        ListeningProgress saved = savedProgress(material);
        MaterialDto dto = new MaterialDto();
        dto.setId(42L);
        when(currentUser.getSubject(authentication)).thenReturn("listener");
        when(progress.findHistory("listener", ContentStatus.PUBLISHED)).thenReturn(List.of(saved));
        when(mapper.toDto(material)).thenReturn(dto);

        var items = service.getHistory(authentication);

        assertThat(items).hasSize(1);
        assertThat(items.get(0).material()).isSameAs(dto);
        assertThat(items.get(0).positionMs()).isEqualTo(25_000L);
        verify(progress).findHistory("listener", ContentStatus.PUBLISHED);
    }

    private static AudioContent publishedMaterial() {
        AudioContent material = new AudioContent();
        material.setId(42L);
        material.setStatus(ContentStatus.PUBLISHED);
        material.setSourceAudio(new MediaAsset());
        material.setDurationMs(120_000L);
        return material;
    }

    private static ListeningProgress savedProgress(AudioContent material) {
        ListeningProgress saved = new ListeningProgress();
        saved.setMaterial(material);
        saved.setSourceVersion(material.getMediaVersion());
        saved.setPositionMs(25_000L);
        saved.setLastListenedAt(Instant.parse("2026-12-16T10:00:00Z"));
        return saved;
    }
}
