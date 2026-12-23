package com.sbertech.app.service;

import com.sbertech.core.dto.AuthorDto;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.core.dto.MaterialDto;
import com.sbertech.core.dto.TagDto;
import com.sbertech.core.dto.CategoryDto;
import com.sbertech.core.dto.FileUrlDto;
import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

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

    @Transactional(readOnly = true)
    public List<AuthorDto> getAuthors() {
        return contentRepository.findPublishedAuthors();
    }

    @Transactional(readOnly = true)
    public AuthorDto.Page getAuthor(long id, String query, int page, int size) {
        String title = query.strip();
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE || title.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проверьте параметры q, page и size");
        }
        AudioContent header = contentRepository.findAuthorHeader(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Автор не найден"));
        var author = header.getAuthor();
        var request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var materials = contentRepository.findByAuthor_IdAndStatusAndTitleContainingIgnoreCase(
                id, ContentStatus.PUBLISHED, title, request);
        return new AuthorDto.Page(id, author.getDisplayName(), author.getBio(),
                mapper.imageUrl(author.getAvatar()), mapper.imageUrl(header.getCover()),
                materials.map(mapper::toDto).getContent(), page, size,
                materials.getTotalElements(), materials.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<MaterialDto> getMaterials() {
        return contentRepository.findAllByStatus(ContentStatus.PUBLISHED).stream().map(mapper::toDto).toList();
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
