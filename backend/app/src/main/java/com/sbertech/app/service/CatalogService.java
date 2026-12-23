package com.sbertech.app.service;

import com.sbertech.core.dto.*;
import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.sbertech.app.entity.ContentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CatalogService {
    private final AudioContentRepository contentRepository;
    private final CategoryRepository categoryRepository;
    private final MaterialMapper mapper;

    @Transactional(readOnly = true)
    public List<CategoryDto> getCategoryList() {
        return categoryRepository.findAll().stream()
                .map(category -> new CategoryDto(category.getId(), category.getName(), category.getDescription()))
                .toList();
    }

    public List<TagDto> getCategories() {
        return null;
    }

    public List<AuthorDto> getAuthors() {
        return null;
    }

    @Transactional(readOnly = true)
    public List<MaterialDto> getMaterials() {
        return contentRepository.findAllByStatus(ContentStatus.PUBLISHED).stream().map(mapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<MaterialDto> getFilteredMaterials(
            Long categoryId, ContentType type, String tag, int page, int size) {

        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Некорректные параметры страницы");
        }

        if (categoryId != null && categoryId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Некорректная категория");
        }

        if (tag != null) {
            tag = tag.trim();

            if (tag.isEmpty() || tag.length() > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Длина тега должна составлять от 1 до 100 символов");
            }
        }

        Page<MaterialDto> materials = contentRepository.findFiltered(
                ContentStatus.PUBLISHED,
                categoryId,
                type,
                tag,
                PageRequest.of(page, size)
        ).map(mapper::toDto);

        return new PageResponse<>(
                materials.getContent(),
                materials.getNumber(),
                materials.getSize(),
                materials.getTotalElements(),
                materials.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public CatalogStatsDto getCatalogStats(ContentType type) {
        long podcasts = contentRepository.countByStatusAndType(
                ContentStatus.PUBLISHED, ContentType.PODCAST);

        long audiobooks = contentRepository.countByStatusAndType(
                ContentStatus.PUBLISHED, ContentType.AUDIOBOOK);

        List<CatalogStatsDto.CategoryStats> categories = contentRepository
                .countByCategory(ContentStatus.PUBLISHED, type)
                .stream()
                .map(category -> new CatalogStatsDto.CategoryStats(
                        category.getId(),
                        category.getName(),
                        category.getCount()
                ))
                .toList();

        return new CatalogStatsDto(
                podcasts + audiobooks,
                podcasts,
                audiobooks,
                categories
        );
    }

    @Transactional(readOnly = true)
    public MaterialDetailsDto getMaterialDetails(Long id) {
        return mapper.toDetails(requirePublished(id));
    }

    @Transactional(readOnly = true)
    public FileUrlDto getAudioStream(Long id) {
        return mapper.toAudioUrl(requirePublished(id));
    }

    private AudioContent requirePublished(Long id) {
        return contentRepository.findById(id)
                .filter(content -> content.getStatus() == ContentStatus.PUBLISHED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Материал не найден"));
    }
}
