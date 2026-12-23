
package com.sbertech.app.controller;

import com.sbertech.core.dto.ListeningHistoryItemDto;
import com.sbertech.core.dto.ProgressDto;
import com.sbertech.core.dto.UserDto;
import com.sbertech.core.dto.SubtitleDto;
import com.sbertech.app.service.SubtitleService;
import com.sbertech.app.service.ListeningHistoryService;
import com.sbertech.app.service.UserProfileService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/rest-api/user")
@AllArgsConstructor
public class UserController {

    private SubtitleService subtitleService;
    private UserProfileService userProfileService;
    private ListeningHistoryService listeningHistoryService;

    //получение интерактивной расшифровки
    @GetMapping("/subtitles/{id}")
    public ResponseEntity<SubtitleDto> getSubtitles(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                subtitleService.getSubtitles(id, authentication)
        );
    }

    //получение выжимки
    @GetMapping("/summary/{id}")
    public ResponseEntity<?> getSummary(@PathVariable Long id) {
        return ResponseEntity.ok(subtitleService.getSummary(id));
    }

    //добавление в избранное
    @PostMapping("/add-to-fav/{id}")
    public ResponseEntity<Void> addToFav(@PathVariable Long id) {
        userProfileService.addToFav(id);
        return ResponseEntity.ok().build();
    }

    //удаление из избранного
    @DeleteMapping("/remove-from-fav/{id}")
    public ResponseEntity<Void> delFromFav(@PathVariable Long id) {
        userProfileService.removeFromFav(id);
        return ResponseEntity.ok().build();
    }

    //оценивание
    @PostMapping("/rate/{id}")
    public ResponseEntity<?> rateMaterial(@PathVariable Long id) {
        return ResponseEntity.ok().build();
    }

    //профиль
    @GetMapping("/profile")
    public ResponseEntity<UserDto> getCurrentUser(Authentication authentication) {
        return ResponseEntity.ok(userProfileService.getUser(authentication));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserDto> uploadAvatar(
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        return ResponseEntity.ok(userProfileService.updateAvatar(file, authentication));
    }

    @DeleteMapping("/avatar")
    public ResponseEntity<UserDto> deleteAvatar(Authentication authentication) {
        return ResponseEntity.ok(userProfileService.deleteAvatar(authentication));
    }

    //настройки
    @GetMapping("/settings")
    public ResponseEntity<?> getSettings() {
        return ResponseEntity.ok(userProfileService.getSettings());
    }

    //история прослушивания
    @GetMapping("/history")
    public ResponseEntity<List<ListeningHistoryItemDto>> getHistory(Authentication authentication) {
        return ResponseEntity.ok(listeningHistoryService.getHistory(authentication));
    }

    //получение прогресса прослушивания
    @GetMapping("/progress/{id}")
    public ResponseEntity<ProgressDto> getProgress(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(listeningHistoryService.getProgress(id, authentication));
    }

    //сохранение прогресса прослушивания
    @PutMapping("/progress/{id}")
    public ResponseEntity<Void> saveProgress(@PathVariable Long id,
                                             @RequestBody ProgressRequest request,
                                             Authentication authentication) {
        listeningHistoryService.saveProgress(id, request.positionMs(), authentication);
        return ResponseEntity.noContent().build();
    }

    public record ProgressRequest(Long positionMs) {}
}
