package com.sbertech.app.service;

import com.sbertech.app.entity.*;
import com.sbertech.app.repository.AppUserRepository;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.CategoryRepository;
import com.sbertech.app.repository.TagRepository;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.core.dto.MaterialDto;
import com.sbertech.core.dto.PageResponse;
import com.sbertech.core.dto.StatusDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

    @Transactional
    public MaterialDetailsDto addMaterial(MultipartFile file, MultipartFile cover, String title,
                                          String description, ContentType type, Long categoryId,
                                          List<String> tags, Authentication authentication) {
        if (title == null || title.isBlank() || title.trim().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Название должно содержать от 1 до 255 символов");
        }
        if (categoryId == null || type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Укажите категорию и тип материала");
        }
        mediaFileService.validateAudio(file);
        if (cover != null) {
            mediaFileService.validateImage(cover);
        }
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Категория не найдена"));
        AppUser author = currentUserService.getOrCreate(authentication);

        AudioContent content = new AudioContent();
        content.setAuthor(author);
        content.setTitle(title.trim());
        content.setDescription(description);
        content.setType(type);
        content.setCategory(category);
        content.setTags(resolveTags(tags));
        content.setSourceAudio(mediaFileService.upload(file, MediaAssetType.ORIGINAL_AUDIO, "audio"));
        if (cover != null) {
            content.setCover(mediaFileService.upload(cover, MediaAssetType.COVER, "covers"));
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
                        .map(mapper::toDetails).toList())
                .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public MaterialDetailsDto getOwnMaterial(Long id, Authentication authentication) {
        return mapper.toDetails(requireOwned(id, authentication));
    }

    @Transactional(readOnly = true)
    public PageResponse<MaterialDetailsDto> getOwnMaterials(
            Authentication authentication, int page, int size) {

        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Некорректные параметры страницы");
        }

        String subject = currentUserService.getSubject(authentication);

        PageRequest pageable = PageRequest.of(
                page, size, Sort.by(Sort.Direction.DESC, "id"));

        Page<MaterialDetailsDto> materials = userRepository
                .findByKeycloakId(subject)
                .map(user -> contentRepository.findAllByAuthor_IdAndStatusNot(
                        user.getId(),
                        ContentStatus.DELETED,
                        pageable
                ).map(mapper::toDetails))
                .orElseGet(() -> Page.empty(pageable));

        return new PageResponse<>(
                materials.getContent(),
                materials.getNumber(),
                materials.getSize(),
                materials.getTotalElements(),
                materials.getTotalPages()
        );
    }

    @Transactional
    public MaterialDetailsDto replaceCover(Long id, MultipartFile file, Authentication authentication) {
        AudioContent content = requireOwnedForUpdate(id, authentication);
        validateEditable(content, false);

        mediaFileService.validateImage(file);

        MediaAsset oldCover = content.getCover();

        content.setCover(mediaFileService.upload(
                file, MediaAssetType.COVER, "covers"));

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

        validateEditable(content, file != null);

        if (title == null || title.isBlank() || title.trim().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Название должно содержать от 1 до 255 символов");
        }

        if (categoryId == null || type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Укажите категорию и тип материала");
        }

        if (file != null) {
            mediaFileService.validateAudio(file);
        }

        if (cover != null) {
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

        MediaAsset oldCover = null;
        MediaAsset oldAudio = null;
        MediaAsset oldStream = null;

        if (cover != null) {
            oldCover = content.getCover();

            content.setCover(mediaFileService.upload(
                    cover, MediaAssetType.COVER, "covers"));
        }

        if (file != null) {
            oldAudio = content.getSourceAudio();
            oldStream = content.getStreamAudio();

            content.setSourceAudio(mediaFileService.upload(
                    file, MediaAssetType.ORIGINAL_AUDIO, "audio"));

            content.setStreamAudio(null);
            content.setDurationMs(null);
            content.setMediaVersion(content.getMediaVersion() + 1);
            content.setStatus(ContentStatus.PROCESSING);

        } else if (content.getStatus() != ContentStatus.DRAFT) {
            content.setStatus(ContentStatus.PENDING_MODERATION);
        }

        contentRepository.saveAndFlush(content);

        if (file != null) {
            transcriptionJobService.createJob(content);
        }

        if (oldCover != null) {
            mediaFileService.deleteAfterCommit(oldCover);
        }

        if (oldAudio != null) {
            mediaFileService.deleteAfterCommit(oldAudio);
        }

        if (oldStream != null &&
                (oldAudio == null || !oldStream.getId().equals(oldAudio.getId()))) {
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
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Материал не найден");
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
