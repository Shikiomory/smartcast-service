package com.sbertech.app.controller;

import com.sbertech.core.dto.MaterialDto;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.app.entity.ContentType;
import com.sbertech.app.service.MaterialService;
import com.sbertech.core.dto.PageResponse;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("rest-api/author")
@AllArgsConstructor
public class AuthorController {
    private MaterialService materialService;

    // Добавление материала
    @PostMapping(value = "/new-material", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MaterialDetailsDto> addMaterial(
            @RequestPart("file") MultipartFile file,
            @RequestPart(value = "cover", required = false) MultipartFile cover,
            @RequestParam("title") String title,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "type", defaultValue = "PODCAST") ContentType type,
            @RequestParam("categoryId") Long categoryId,
            @RequestParam(value = "tags", required = false) List<String> tags,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(materialService.addMaterial(
                file, cover, title, description, type, categoryId, tags, authentication));
    }

    @GetMapping(value = "/materials", params = {"!page", "!size"})
    public ResponseEntity<List<MaterialDetailsDto>> getOwnMaterials(Authentication authentication) {
        return ResponseEntity.ok(materialService.getOwnMaterials(authentication));
    }

    @GetMapping("/materials")
    public ResponseEntity<PageResponse<MaterialDetailsDto>> getOwnMaterials(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ResponseEntity.ok(
                materialService.getOwnMaterials(authentication, page, size)
        );
    }

    @GetMapping("/materials/{id}")
    public ResponseEntity<MaterialDetailsDto> getOwnMaterial(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(materialService.getOwnMaterial(id, authentication));
    }

    @PostMapping(value = "/materials/{id}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MaterialDetailsDto> replaceCover(@PathVariable Long id,
                                                          @RequestPart("file") MultipartFile file,
                                                          Authentication authentication) {
        return ResponseEntity.ok(materialService.replaceCover(id, file, authentication));
    }

    // Изменение материала
    @PostMapping(
            value = "/edit/{id}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<MaterialDetailsDto> editMaterial(
            @PathVariable Long id,
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestPart(value = "cover", required = false) MultipartFile cover,
            @RequestParam("title") String title,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam("type") ContentType type,
            @RequestParam("categoryId") Long categoryId,
            @RequestParam(value = "tags", required = false) List<String> tags,
            Authentication authentication) {

        return ResponseEntity.ok(materialService.editMaterial(
                id, file, cover, title, description, type,
                categoryId, tags, authentication));
    }

    // Удаление материала
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Void> deleteMaterial(
            @PathVariable Long id,
            Authentication authentication) {

        materialService.deleteMaterial(id, authentication);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/status/{id}")
    public ResponseEntity<?> getStatus(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(materialService.getStatus(id, authentication));
    }
}
