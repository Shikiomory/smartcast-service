package com.sbertech.app.controller;

import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
import com.sbertech.core.dto.ContentStatisticsDto;
import com.sbertech.core.dto.TagDto;
import com.sbertech.core.dto.UserDto;
import com.sbertech.app.service.TagService;
import com.sbertech.app.service.UserService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("rest-api/admin")
@AllArgsConstructor
public class AdminController {
    private TagService tagService;
    private UserService userService;

    @GetMapping("/users")
    public List<AdminUserDto> getUsers(@RequestParam(required = false) String search,
                                       @RequestParam(defaultValue = "0") int offset,
                                       @RequestParam(defaultValue = "20") int limit) {
        return userService.getUsers(search, offset, limit);
    }

    @GetMapping("/clients")
    public List<AdminUserDto> getClients(@RequestParam(defaultValue = "0") int offset,
                                         @RequestParam(defaultValue = "20") int limit) {
        return userService.getUsersByRole(RoleEnum.USER, offset, limit);
    }

    @GetMapping("/moderators")
    public List<AdminUserDto> getModerators(@RequestParam(defaultValue = "0") int offset,
                                            @RequestParam(defaultValue = "20") int limit) {
        return userService.getUsersByRole(RoleEnum.MODERATOR, offset, limit);
    }

    @GetMapping("/authors")
    public List<AdminUserDto> getAuthors(@RequestParam(defaultValue = "0") int offset,
                                         @RequestParam(defaultValue = "20") int limit) {
        return userService.getUsersByRole(RoleEnum.AUTHOR, offset, limit);
    }


    //добавление пользователя
    @PostMapping("/new-user")
    public ResponseEntity<UserDto> addUser(@RequestBody UserDto userDto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.addUser(userDto));
    }

    //удаление пользователя
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }


    @GetMapping("/stats")
    public ContentStatisticsDto getContentStatistics() {
        return userService.getContentStatistics();
    }

    @GetMapping("/users/{id}/stats")
    public ContentStatisticsDto getUserStatistics(@PathVariable String id) {
        return userService.getUserStatistics(id);
    }

    @PutMapping(path = "/users/{id}/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable String id, @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request.password());
    }

    public record ResetPasswordRequest(String password) {
        @Override
        public String toString() {
            return "ResetPasswordRequest";
        }
    }

    //блокировка пользователя
    @PostMapping("/block/{id}")
    public ResponseEntity<Void> blockUser(@PathVariable String id, Authentication authentication) {
        userService.blockUser(id, authentication);
        return ResponseEntity.noContent().build();
    }

    //разблокировка пользователя
    @PostMapping("/unblock/{id}")
    public ResponseEntity<Void> unblockUser(@PathVariable String id) {
        userService.unblockUser(id);
        return ResponseEntity.noContent().build();
    }


    //добавление тегов
    @PostMapping("/new-tag")
    public ResponseEntity<TagDto> addTag(@RequestBody TagDto tagDto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tagService.addTag(tagDto));
    }

    //удаление тегов
    @DeleteMapping("/delete/tag/{id}")
    public ResponseEntity<Void> deleteTag(@PathVariable Long id) {
        tagService.deleteTag(id);
        return ResponseEntity.noContent().build();
    }

    //изменение тегов
    @PostMapping("/edit/tag/{id}")
    public ResponseEntity<TagDto> editTag(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tagService.editTag(id));
    }
}
