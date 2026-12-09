package com.sbertech.app.config;

import com.sbertech.app.repository.AccountAccessRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class AccountAccessFilter extends OncePerRequestFilter {
    private final AccountAccessRepository accountAccess;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication == null ? null : authentication.getPrincipal();
        String subject;
        Instant issuedAt;
        if (principal instanceof OidcUser user) {
            subject = user.getSubject();
            issuedAt = user.getIdToken().getIssuedAt();
        } else if (principal instanceof Jwt jwt) {
            subject = jwt.getSubject();
            issuedAt = jwt.getIssuedAt();
        } else {
            chain.doFilter(request, response);
            return;
        }

        if (accountAccess.isRevoked(subject, issuedAt)) {
            if (principal instanceof OidcUser) {
                var session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            }
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, response);
    }
}
