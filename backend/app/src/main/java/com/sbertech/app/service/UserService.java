package com.sbertech.app.service;

import com.sbertech.app.repository.AccountAccessRepository;
import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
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

    private void validatePage(int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "offset должен быть неотрицательным, limit — от 1 до 100");
        }
    }
}
