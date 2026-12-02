package com.sbertech.app.controller;

import com.sbertech.app.config.AccountAccessFilter;
import com.sbertech.app.entity.ContentType;
import com.sbertech.app.repository.AccountAccessRepository;
import com.sbertech.app.repository.AppUserRepository;
import com.sbertech.app.service.AuthService;
import com.sbertech.app.service.CatalogService;
import com.sbertech.app.service.CurrentUserService;
import com.sbertech.app.service.KeycloakAdminService;
import com.sbertech.app.service.MaterialService;
import com.sbertech.app.service.TagService;
import com.sbertech.app.service.UserService;
import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.security.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(MediaApiSecurityTest.TestConfig.class)
@WebAppConfiguration
@TestPropertySource(properties = {
        "spring.security.oauth2.client.registration.keycloak.client-id=test-client",
        "frontend.url=http://localhost:5173"
})
class MediaApiSecurityTest {
    @Autowired WebApplicationContext context;
    @Autowired MaterialService materials;
    @Autowired CatalogService catalog;
    @Autowired KeycloakAdminService keycloak;
    @Autowired AccountAccessRepository accountAccess;
    @Autowired AccountAccessFilter accountAccessFilter;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(materials, catalog, keycloak, accountAccess);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .addFilters(accountAccessFilter).build();
    }

    @Test
    void authorMultipartContractAcceptsMetadataAndFileAndReturns201() throws Exception {
        var file = audio();
        MaterialDetailsDto response = new MaterialDetailsDto();
        response.setId(42L);
        response.setAudioUrl("https://storage.example/audio.mp3");
        response.setStatus("PENDING_MODERATION");
        when(materials.addMaterial(any(), isNull(), eq("Episode"), isNull(), eq(ContentType.PODCAST),
                eq(2L), any(Authentication.class))).thenReturn(response);

        mvc.perform(multipart("/rest-api/author/new-material").file(file)
                        .param("title", "Episode").param("categoryId", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.audioUrl").value("https://storage.example/audio.mp3"))
                .andExpect(jsonPath("$.status").value("PENDING_MODERATION"));
        verify(materials).addMaterial(any(), isNull(), eq("Episode"), isNull(), eq(ContentType.PODCAST),
                eq(2L), any(Authentication.class));
    }

    @Test
    void oidcSessionCanUseTheSameUploadController() throws Exception {
        mvc.perform(multipart("/rest-api/author/new-material").file(audio())
                        .param("title", "Episode").param("categoryId", "2")
                        .with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isCreated());
        verify(materials).addMaterial(any(), isNull(), eq("Episode"), isNull(), eq(ContentType.PODCAST),
                eq(2L), any(Authentication.class));
    }

    @Test
    void listenerCannotUploadAndServiceIsNeverCalled() throws Exception {
        mvc.perform(multipart("/rest-api/author/new-material").file(audio())
                        .param("title", "Episode").param("categoryId", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LISTENER"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(materials);
    }

    @Test
    void guestUploadRequiresAuthentication() throws Exception {
        int status = mvc.perform(multipart("/rest-api/author/new-material").file(audio())
                        .param("title", "Episode").param("categoryId", "2"))
                .andReturn().getResponse().getStatus();
        assertTrue(status == 401 || status / 100 == 3, "Guest must authenticate before upload");
        verifyNoInteractions(materials);
    }

    @Test
    void fileAndTitleAreRequiredByTheMultipartContract() throws Exception {
        mvc.perform(multipart("/rest-api/author/new-material").file(audio()).param("categoryId", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/rest-api/author/new-material").param("title", "Episode").param("categoryId", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(materials);
    }

    @Test
    void publicCatalogCanBeReadWithoutLogin() throws Exception {
        when(catalog.getMaterials()).thenReturn(List.of());
        mvc.perform(get("/rest-api/public/materials"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void actualModeratorRouteIsForbiddenToListener() throws Exception {
        mvc.perform(get("/rest-api/moderator/materials")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LISTENER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void guestAndNonAdminCannotManageAccounts() throws Exception {
        int guestStatus = mvc.perform(get("/rest-api/admin/users"))
                .andReturn().getResponse().getStatus();
        assertTrue(guestStatus == 401 || guestStatus / 100 == 3);

        for (String role : List.of("ROLE_USER", "ROLE_AUTHOR", "ROLE_MODERATOR")) {
            var account = jwt().authorities(new SimpleGrantedAuthority(role));
            mvc.perform(get("/rest-api/admin/users").with(account)).andExpect(status().isForbidden());
            mvc.perform(post("/rest-api/admin/block/user-id").with(account)).andExpect(status().isForbidden());
            mvc.perform(post("/rest-api/admin/unblock/user-id").with(account)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(keycloak);
    }

    @Test
    void adminCanSearchAndChangeAccountStatus() throws Exception {
        var admin = jwt().jwt(token -> token.subject("admin-id"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        when(keycloak.getUsers("alice@example.test", 20, 10)).thenReturn(List.of(
                new AdminUserDto("user-id", "alice", "alice@example.test", "Alice", null,
                        Set.of(RoleEnum.USER), true)));

        mvc.perform(get("/rest-api/admin/users").with(admin)
                        .param("search", " alice@example.test ").param("offset", "20").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("user-id"))
                .andExpect(jsonPath("$[0].roles[0]").value("USER"))
                .andExpect(jsonPath("$[0].blocked").value(true));
        mvc.perform(post("/rest-api/admin/block/user-id").with(admin)).andExpect(status().isNoContent());
        mvc.perform(post("/rest-api/admin/unblock/user-id").with(admin)).andExpect(status().isNoContent());
        verify(keycloak).setUserEnabled("user-id", false);
        verify(keycloak).setUserEnabled("user-id", true);
        verify(keycloak).logoutUser("user-id");
        verify(accountAccess).block("user-id");
        verify(accountAccess).unblock("user-id");
    }

    @Test
    void invalidPageAndSelfBlockAreRejectedBeforeCallingKeycloak() throws Exception {
        var admin = oidcLogin().idToken(token -> token.subject("admin-id"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        mvc.perform(get("/rest-api/admin/users").with(admin).param("limit", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/rest-api/admin/block/admin-id").with(admin))
                .andExpect(status().isConflict());
        verifyNoInteractions(keycloak);
    }

    @Test
    void blockedAccountLosesAccessWithExistingOidcSessionAndBearerToken() throws Exception {
        var author = new SimpleGrantedAuthority("ROLE_AUTHOR");
        var bearer = jwt().jwt(token -> token.subject("listener")).authorities(author);
        var signedIn = mvc.perform(get("/rest-api/auth/status")
                        .with(oidcLogin().idToken(token -> token.subject("listener")).authorities(author)))
                .andExpect(status().isOk())
                .andReturn();
        var session = (MockHttpSession) signedIn.getRequest().getSession(false);
        assertTrue(session != null, "OIDC login must have a session");
        mvc.perform(get("/rest-api/author/materials").with(bearer)).andExpect(status().isOk());

        when(accountAccess.isRevoked(eq("listener"), any())).thenReturn(true);
        mvc.perform(get("/rest-api/auth/status").session(session)).andExpect(status().isUnauthorized());
        assertTrue(session.isInvalid(), "The blocked user's local session must be invalidated");
        mvc.perform(get("/rest-api/author/materials").with(bearer)).andExpect(status().isUnauthorized());
    }

    private MockMultipartFile audio() {
        return new MockMultipartFile("file", "episode.mp3", "audio/mpeg", new byte[]{1, 2, 3});
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, AuthorController.class, PublicController.class, AdminController.class,
            AuthController.class, AuthService.class, AccountAccessFilter.class, UserService.class,
            CurrentUserService.class})
    static class TestConfig {
        @Bean MaterialService materialService() { return mock(MaterialService.class); }
        @Bean CatalogService catalogService() { return mock(CatalogService.class); }
        @Bean KeycloakAdminService keycloakAdminService() { return mock(KeycloakAdminService.class); }
        @Bean TagService tagService() { return mock(TagService.class); }
        @Bean AppUserRepository appUserRepository() { return mock(AppUserRepository.class); }
        @Bean AccountAccessRepository accountAccessRepository() { return mock(AccountAccessRepository.class); }
        @Bean JwtDecoder jwtDecoder() { return mock(JwtDecoder.class); }

        @Bean
        ClientRegistrationRepository clientRegistrationRepository() {
            ClientRegistration registration = ClientRegistration.withRegistrationId("keycloak")
                    .clientId("test-client").clientSecret("test-secret")
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("http://localhost/login/oauth2/code/keycloak")
                    .authorizationUri("http://localhost/authorize").tokenUri("http://localhost/token")
                    .userInfoUri("http://localhost/userinfo").userNameAttributeName("sub")
                    .jwkSetUri("http://localhost/jwks").scope("openid").build();
            return new InMemoryClientRegistrationRepository(registration);
        }
    }
}
