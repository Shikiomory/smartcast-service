package com.sbertech.app.service;

import com.sbertech.app.entity.*;
import com.sbertech.app.repository.AppUserRepository;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.CategoryRepository;
import com.sbertech.app.repository.TagRepository;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.core.dto.StatusDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MaterialService {
    private final AudioContentRepository contentRepository;
    private final CategoryRepository categoryRepository;
    private final AppUserRepository userRepository;
    private final TagRepository tagRepository;
    private final CurrentUserService currentUserService;
    private final MediaFileService mediaFileService;
    private final MaterialMapper mapper;
    private final TranscriptionJobService transcriptionJobService;

    /**
     * Совместимость со старым вызовом без тегов.
     */
    @Transactional
    public MaterialDetailsDto addMaterial(MultipartFile file, MultipartFile cover, String title,
                                          String description, ContentType type, Long categoryId,
                                          Authentication authentication) {
        return addMaterial(file, cover, title, description, type, categoryId, null, authentication);
    }

    @Transactional
    public MaterialDetailsDto addMaterial(MultipartFile file, MultipartFile cover, String title,
                                          String description, ContentType type, Long categoryId,
                                          List<String> tags, Authentication authentication) {
        validateTitle(title);

        if (categoryId == null || type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Укажите категорию и тип материала");
        }

        mediaFileService.validateAudio(file);
        if (cover != null && !cover.isEmpty()) {
            mediaFileService.validateImage(cover);
        }

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Категория не найдена"));
        AppUser author = currentUserService.getOrCreate(authentication);
        String userId = currentUserService.getSubject(authentication);

        AudioContent content = new AudioContent();
        content.setAuthor(author);
        content.setTitle(title.trim());
        content.setDescription(description);
        content.setType(type);
        content.setCategory(category);
        content.setTags(resolveTags(tags));

        if (file != null && !file.isEmpty()) {
            content.setSourceAudio(mediaFileService.upload(
                    file, MediaAssetType.ORIGINAL_AUDIO, "audio", userId));
        }
        if (cover != null && !cover.isEmpty()) {
            content.setCover(mediaFileService.upload(
                    cover, MediaAssetType.COVER, "covers", userId));
        }

        content.setStatus(ContentStatus.PROCESSING);
        contentRepository.saveAndFlush(content);
        transcriptionJobService.createJob(content);
        return mapper.toDetails(content);
    }

    @Transactional(readOnly = true)
    public List<MaterialDetailsDto> getOwnMaterials(Authentication authentication) {
        String subject = currentUserService.getSubject(authentication);
        return userRepository.findByKeycloakId(subject)
                .map(user -> contentRepository.findAllByAuthor_Id(user.getId()).stream()
                        .filter(content -> content.getStatus() != ContentStatus.DELETED)
                        .map(mapper::toDetails)
                        .toList())
                .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public MaterialDetailsDto getOwnMaterial(Long id, Authentication authentication) {
        return mapper.toDetails(requireOwned(id, authentication));
    }

    @Transactional
    public MaterialDetailsDto replaceCover(Long id, MultipartFile file,
                                           Authentication authentication) {
        AudioContent content = requireOwnedForUpdate(id, authentication);
        validateEditable(content, false);

        mediaFileService.validateImage(file);

        String userId = currentUserService.getSubject(authentication);

        MediaAsset oldCover = content.getCover();

        MediaAsset newCover = mediaFileService.upload(
                file, MediaAssetType.COVER, "covers", userId);

        content.setCover(newCover);

        if (content.getStatus() != ContentStatus.DRAFT) {
            content.setStatus(ContentStatus.PENDING_MODERATION);
        }

        contentRepository.saveAndFlush(content);

        if (oldCover != null) {
            mediaFileService.deleteAfterCommit(oldCover);
        }

        return mapper.toDetails(content);
    }

    @Transactional(readOnly = true)
    public StatusDto getStatus(Long id, Authentication authentication) {
        AudioContent content = requireOwned(id, authentication);
        return new StatusDto(content.getId(), content.getStatus().name());
    }

    @Transactional
    public MaterialDetailsDto editMaterial(
            Long id, MultipartFile file, MultipartFile cover,
            String title, String description, ContentType type,
            Long categoryId, List<String> tags,
            Authentication authentication) {

        AudioContent content = requireOwnedForUpdate(id, authentication);
        boolean replacingAudio = file != null && !file.isEmpty();
        boolean replacingCover = cover != null && !cover.isEmpty();

        validateEditable(content, replacingAudio);
        validateTitle(title);

        if (categoryId == null || type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Укажите категорию и тип материала");
        }

        if (replacingAudio) {
            mediaFileService.validateAudio(file);
        }
        if (replacingCover) {
            mediaFileService.validateImage(cover);
        }

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Категория не найдена"));

        content.setTitle(title.trim());
        content.setDescription(description);
        content.setType(type);
        content.setCategory(category);

        Set<Tag> resolvedTags = resolveTags(tags);
        content.getTags().clear();
        content.getTags().addAll(resolvedTags);

        String userId = currentUserService.getSubject(authentication);
        MediaAsset oldCover = null;
        MediaAsset oldAudio = null;
        MediaAsset oldStream = null;

        if (replacingCover) {
            oldCover = content.getCover();
            content.setCover(mediaFileService.upload(
                    cover, MediaAssetType.COVER, "covers", userId));
        }

        if (replacingAudio) {
            oldAudio = content.getSourceAudio();
            oldStream = content.getStreamAudio();

            content.setSourceAudio(mediaFileService.upload(
                    file, MediaAssetType.ORIGINAL_AUDIO, "audio", userId));
            content.setStreamAudio(null);
            content.setDurationMs(null);
            content.setMediaVersion(content.getMediaVersion() + 1);
            content.setStatus(ContentStatus.PROCESSING);
        } else if (content.getStatus() != ContentStatus.DRAFT) {
            content.setStatus(ContentStatus.PENDING_MODERATION);
        }

        contentRepository.saveAndFlush(content);

        if (replacingAudio) {
            transcriptionJobService.createJob(content);
        }
        if (oldCover != null) {
            mediaFileService.deleteAfterCommit(oldCover);
        }
        if (oldAudio != null) {
            mediaFileService.deleteAfterCommit(oldAudio);
        }
        if (oldStream != null
                && (oldAudio == null || !oldStream.getId().equals(oldAudio.getId()))) {
            mediaFileService.deleteAfterCommit(oldStream);
        }

        return mapper.toDetails(content);
    }

    @Transactional
    public void deleteMaterial(Long id, Authentication authentication) {
        AudioContent content = requireOwnedForUpdate(id, authentication);

        if (content.getStatus() == ContentStatus.UPLOADING
                || content.getStatus() == ContentStatus.PROCESSING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Нельзя удалить материал во время обработки");
        }

        content.setStatus(ContentStatus.DELETED);
        contentRepository.saveAndFlush(content);
    }

    private void validateTitle(String title) {
        if (title == null || title.isBlank() || title.trim().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Название должно содержать от 1 до 255 символов");
        }
    }

    private void validateEditable(AudioContent content, boolean replacingAudio) {
        switch (content.getStatus()) {
            case UPLOADING, PROCESSING ->
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Дождитесь завершения обработки материала");
            case HIDDEN ->
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Редактирование скрытого материала запрещено");
            case DELETED ->
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Материал не найден");
            case PROCESSING_ERROR -> {
                if (!replacingAudio) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Для повторной обработки замените аудиофайл");
                }
            }
            default -> {
            }
        }
    }

    private Set<Tag> resolveTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return new HashSet<>();
        }

        List<String> names = tags.stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .map(String::trim)
                .distinct()
                .sorted()
                .toList();

        if (names.isEmpty()) {
            return new HashSet<>();
        }

        if (names.stream().anyMatch(name -> name.length() > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Длина тега не должна превышать 100 символов");
        }

        names.forEach(tagRepository::insertIfAbsent);
        return new HashSet<>(tagRepository.findAllByNameIn(names));
    }

    private AudioContent requireOwned(Long id, Authentication authentication) {
        AudioContent content = contentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Материал не найден"));
        return checkOwnership(content, authentication);
    }

    private AudioContent requireOwnedForUpdate(Long id, Authentication authentication) {
        AudioContent content = contentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Материал не найден"));
        return checkOwnership(content, authentication);
    }

    private AudioContent checkOwnership(AudioContent content, Authentication authentication) {
        if (content.getStatus() == ContentStatus.DELETED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Материал не найден");
        }

        String subject = currentUserService.getSubject(authentication);
        if (!content.getAuthor().getKeycloakId().equals(subject)
                && !currentUserService.isAdmin(authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Материал принадлежит другому автору");
        }

        return content;
    }
}