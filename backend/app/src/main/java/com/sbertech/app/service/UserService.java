package com.sbertech.app.service;

import com.sbertech.app.repository.AccountAccessRepository;
import com.sbertech.app.repository.ContentStatisticsRepository;
import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
import com.sbertech.core.dto.ContentStatisticsDto;
import com.sbertech.core.dto.UserDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {
    private final KeycloakAdminService keycloak;
    private final CurrentUserService currentUser;
    private final AccountAccessRepository accountAccess;
    private final ContentStatisticsRepository contentStatistics;

    public List<AdminUserDto> getUsers(String search, int offset, int limit) {
        validatePage(offset, limit);
        return keycloak.getUsers(search == null ? "" : search.strip(), offset, limit);
    }

    public List<AdminUserDto> getUsersByRole(RoleEnum role, int offset, int limit) {
        validatePage(offset, limit);
        return keycloak.getUsersByRole(role, offset, limit);
    }

    public UserDto addUser(UserDto userDto) {
        return null;
    }

    public void deleteUser(Long id) {
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void blockUser(String id, Authentication authentication) {
        if (id.equals(currentUser.getSubject(authentication))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя заблокировать свой аккаунт");
        }
        accountAccess.lock(id);
        keycloak.setUserEnabled(id, false);
        accountAccess.block(id);
        keycloak.logoutUser(id);
    }

    @Transactional
    public void unblockUser(String id) {
        accountAccess.lock(id);
        keycloak.setUserEnabled(id, true);
        accountAccess.unblock(id);
    }

    public ContentStatisticsDto getContentStatistics() {
        return contentStatistics.getTotals();
    }

    public ContentStatisticsDto getUserStatistics(String id) {
        keycloak.requireUser(id);
        return contentStatistics.getTotalsForUser(id);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void resetPassword(String id, String password) {
        if (password == null || password.isBlank() || password.length() > 256) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Нужен непустой пароль до 256 символов");
        }
        accountAccess.lock(id);
        keycloak.resetPassword(id, password);
        try {
            keycloak.logoutUser(id);
        } finally {
            accountAccess.revokeSessions(id);
        }
    }

    private void validatePage(int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "offset должен быть неотрицательным, limit — от 1 до 100");
        }
    }
}
