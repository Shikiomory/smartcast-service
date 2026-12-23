package com.sbertech.app.controller;

import com.sbertech.core.dto.AuthorDto;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.core.dto.MaterialDto;
import com.sbertech.core.dto.TagDto;
import com.sbertech.core.dto.CategoryDto;
import com.sbertech.core.dto.FileUrlDto;
import com.sbertech.app.service.CatalogService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("rest-api/public")
@AllArgsConstructor
public class PublicController {
    private CatalogService catalogService;

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryDto>> getCategories() {
        return ResponseEntity.ok(catalogService.getCategoryList());
    }

    //просмотр категорий
    @GetMapping("/tags")
    public ResponseEntity<List<TagDto>> getTags() {
        return ResponseEntity.ok(catalogService.getCategories());
    }

    //просмотр авторов
    @GetMapping("/authors")
    public ResponseEntity<List<AuthorDto>> getAuthors() {
        return ResponseEntity.ok(catalogService.getAuthors());
    }

    @GetMapping("/authors/{id}")
    public AuthorDto.Page getAuthor(@PathVariable long id,
                                    @RequestParam(defaultValue = "") String q,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return catalogService.getAuthor(id, q, page, size);
    }

    //просмотр материалов (фильтры тут будут)
    @GetMapping("/materials")
    public ResponseEntity<List<MaterialDto>> getMaterials() {
        return ResponseEntity.ok(catalogService.getMaterials());
    }

    //просмотр материала
    @GetMapping("/materials/{id}")
    public ResponseEntity<MaterialDetailsDto> getMaterialDetails(@PathVariable Long id) {
        return ResponseEntity.ok(catalogService.getMaterialDetails(id));
    }

    // получение аудио для плеера
    @GetMapping("/stream/{id}")
    public ResponseEntity<FileUrlDto> getAudioStream(@PathVariable Long id) {
        return ResponseEntity.ok(catalogService.getAudioStream(id));
    }

    @GetMapping("/hello")
    public ResponseEntity<String> getHello() {
        return ResponseEntity.ok("Hello");
    }

    @GetMapping("/auth/login")
    public ResponseEntity<Void> login() {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/oauth2/authorization/keycloak")).build();
    }
}
