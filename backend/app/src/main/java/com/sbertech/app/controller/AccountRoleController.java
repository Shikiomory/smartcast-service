package com.sbertech.app.controller;

import com.sbertech.app.service.CurrentUserService;
import com.sbertech.app.service.KeycloakAdminService;
import com.sbertech.core.RoleEnum;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/rest-api")
@RequiredArgsConstructor
public class AccountRoleController {
    private static final SimpleGrantedAuthority AUTHOR = new SimpleGrantedAuthority("ROLE_AUTHOR");

    private final KeycloakAdminService keycloak;
    private final CurrentUserService currentUser;
    private final SecurityContextRepository securityContexts;

    @PutMapping("/admin/users/{id}/roles/{role}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void grantRole(@PathVariable String id, @PathVariable RoleEnum role) {
        keycloak.grantRole(id, role);
    }

    @PutMapping("/user/become-author")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void becomeAuthor(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        keycloak.grantRole(currentUser.getSubject(authentication), RoleEnum.AUTHOR);
        if (!(authentication instanceof OAuth2AuthenticationToken login) || login.getAuthorities().contains(AUTHOR)) {
            return;
        }

        // Keep the original OIDC principal and signed tokens. Only this browser session gains AUTHOR.
        var updated = login.toBuilder().authorities(roles -> roles.add(AUTHOR)).build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(updated);
        request.changeSessionId();
        SecurityContextHolder.setContext(context);
        securityContexts.saveContext(context, request, response);
    }
}
