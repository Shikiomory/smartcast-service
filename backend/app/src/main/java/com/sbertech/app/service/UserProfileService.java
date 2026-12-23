package com.sbertech.app.service;

import com.sbertech.app.entity.AppUser;
import com.sbertech.app.entity.MediaAsset;
import com.sbertech.app.entity.MediaAssetType;
import com.sbertech.app.repository.AppUserRepository;
import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.SettingsDto;
import com.sbertech.core.dto.UserDto;
import com.sbertech.db.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private static final Duration AVATAR_URL_TTL = Duration.ofHours(1);

    private final AppUserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final MediaFileService mediaFileService;
    private final FileStorageService storageService;

    public void addToFav(Long id) {
    }

    public void removeFromFav(Long id) {
    }

    public void rateMaterial(Long id) {
    }

    @Transactional(readOnly = true)
    public UserDto getUser(Authentication authentication) {
        AppUser user = currentUserService.getOrCreate(authentication);
        return toDto(user, authentication);
    }

    @Transactional
    public UserDto updateAvatar(MultipartFile file, Authentication authentication) {
        mediaFileService.validateImage(file);

        String subject = currentUserService.getSubject(authentication);
        AppUser user = currentUserService.getOrCreate(authentication);

        MediaAsset oldAvatar = user.getAvatar();

        // ВАЖНО: порядок аргументов как в MediaFileService: (file, type, subFolder, userId)
        MediaAsset newAvatar = mediaFileService.upload(
                file,
                MediaAssetType.AVATAR,
                "avatars",
                subject
        );

        user.setAvatar(newAvatar);
        userRepository.saveAndFlush(user);

        if (oldAvatar != null) {
            mediaFileService.deleteAfterCommit(oldAvatar);
        }

        return toDto(user, authentication);
    }

    @Transactional
    public UserDto deleteAvatar(Authentication authentication) {
        AppUser user = currentUserService.getOrCreate(authentication);
        MediaAsset oldAvatar = user.getAvatar();

        user.setAvatar(null);
        userRepository.saveAndFlush(user);

        if (oldAvatar != null) {
            mediaFileService.deleteAfterCommit(oldAvatar);
        }

        return toDto(user, authentication);
    }

    public SettingsDto getSettings() {
        return null;
    }

    private UserDto toDto(AppUser user, Authentication authentication) {
        UserDto dto = new UserDto();
        dto.setId(user.getId());

        if (authentication != null) {
            Object principal = authentication.getPrincipal();
            if (principal instanceof OidcUser oidc) {
                dto.setUsername(oidc.getPreferredUsername());
                dto.setEmail(oidc.getEmail());
                dto.setFirstName(oidc.getGivenName());
                dto.setLastName(oidc.getFamilyName());
            } else if (principal instanceof Jwt jwt) {
                dto.setUsername(jwt.getClaimAsString("preferred_username"));
                dto.setEmail(jwt.getClaimAsString("email"));
                dto.setFirstName(jwt.getClaimAsString("given_name"));
                dto.setLastName(jwt.getClaimAsString("family_name"));
            }
        }

        // если displayName в БД заполнен — можно использовать как fallback для username
        if ((dto.getUsername() == null || dto.getUsername().isBlank()) && user.getDisplayName() != null) {
            dto.setUsername(user.getDisplayName());
        }

        MediaAsset avatar = user.getAvatar();
        if (avatar != null) {
            dto.setAvatarUrl(storageService.generatePresignedUrl(
                    avatar.getBucket(),
                    avatar.getObjectKey(),
                    AVATAR_URL_TTL
            ));
        }
        return dto;
    }
}