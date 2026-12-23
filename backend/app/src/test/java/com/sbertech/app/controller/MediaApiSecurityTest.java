package com.sbertech.app.controller;

import com.sbertech.app.config.AccountAccessFilter;
import com.sbertech.app.entity.Category;
import com.sbertech.app.entity.ContentType;
import com.sbertech.app.repository.AccountAccessRepository;
import com.sbertech.app.repository.AppUserRepository;
import com.sbertech.app.repository.CategoryRepository;
import com.sbertech.app.repository.ContentStatisticsRepository;
import com.sbertech.app.service.AdminMetricsService;
import com.sbertech.app.service.AuthService;
import com.sbertech.app.service.CatalogService;
import com.sbertech.app.service.ComplainService;
import com.sbertech.app.service.CurrentUserService;
import com.sbertech.app.service.KeycloakAdminService;
import com.sbertech.app.service.MaterialService;
import com.sbertech.app.service.MaterialEngagementService;
import com.sbertech.app.service.ModerationService;
import com.sbertech.app.service.PlaylistService;
import com.sbertech.app.service.TagService;
import com.sbertech.app.service.UserService;
import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
import com.sbertech.core.dto.ContentStatisticsDto;
import com.sbertech.app.service.ListeningHistoryService;
import com.sbertech.app.service.SubtitleService;
import com.sbertech.app.service.UserProfileService;
import com.sbertech.core.dto.ListeningHistoryItemDto;
import com.sbertech.core.dto.MaterialDto;
import com.sbertech.core.dto.ProgressDto;
import com.sbertech.core.dto.MaterialDetailsDto;
import com.sbertech.core.dto.PlaylistDto;
import com.sbertech.security.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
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
    @Autowired MaterialEngagementService engagement;
    @Autowired CatalogService catalog;
    @Autowired ModerationService moderation;
    @Autowired CategoryRepository categories;
    @Autowired PlaylistService playlists;
    @Autowired ListeningHistoryService history;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired KeycloakAdminService keycloak;
    @Autowired ContentStatisticsRepository contentStatistics;
    @Autowired AdminMetricsService metrics;
    @Autowired AccountAccessRepository accountAccess;
    @Autowired AccountAccessFilter accountAccessFilter;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(materials, engagement, catalog, moderation, categories, playlists, history, jwtDecoder, keycloak, accountAccess,
                contentStatistics, metrics);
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
                eq(2L), isNull(), any(Authentication.class))).thenReturn(response);

        mvc.perform(multipart("/rest-api/author/new-material").file(file)
                        .param("title", "Episode").param("categoryId", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.audioUrl").value("https://storage.example/audio.mp3"))
                .andExpect(jsonPath("$.status").value("PENDING_MODERATION"));
        verify(materials).addMaterial(any(), isNull(), eq("Episode"), isNull(), eq(ContentType.PODCAST),
                eq(2L), isNull(), any(Authentication.class));
    }

    @Test
    void uploadForwardsRepeatedTagParameters() throws Exception {
        mvc.perform(multipart("/rest-api/author/new-material").file(audio())
                        .param("title", "Episode").param("categoryId", "2")
                        .param("tags", "Java", "Spring")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isCreated());

        verify(materials).addMaterial(any(), isNull(), eq("Episode"), isNull(), eq(ContentType.PODCAST),
                eq(2L), eq(List.of("Java", "Spring")), any(Authentication.class));
    }

    @Test
    void oidcSessionCanUseTheSameUploadController() throws Exception {
        mvc.perform(multipart("/rest-api/author/new-material").file(audio())
                        .param("title", "Episode").param("categoryId", "2")
                        .with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_AUTHOR"))))
                .andExpect(status().isCreated());
        verify(materials).addMaterial(any(), isNull(), eq("Episode"), isNull(), eq(ContentType.PODCAST),
                eq(2L), isNull(), any(Authentication.class));
    }

    @Test
    void listenerCannotUploadAndServiceIsNeverCalled() throws Exception {
        mvc.perform(multipart("/rest-api/author/new-material").file(audio())
                        .param("title", "Episode").param("categoryId", "2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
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

    @ParameterizedTest
    @ValueSource(strings = {"USER", "AUTHOR"})
    void onlyModeratorsAndAdminsCanApproveMaterial(String role) throws Exception {
        mvc.perform(post("/rest-api/moderator/approve/42")
                        .header(HttpHeaders.AUTHORIZATION, bearerForRole(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(moderation);
    }

    @ParameterizedTest
    @ValueSource(strings = {"MODERATOR", "ADMIN"})
    void realmRoleAllowsModeration(String role) throws Exception {
        mvc.perform(post("/rest-api/moderator/approve/42")
                        .header(HttpHeaders.AUTHORIZATION, bearerForRole(role)))
                .andExpect(status().isOk());
        verify(moderation).approveMaterial(42L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"USER", "AUTHOR", "MODERATOR"})
    void nonAdminsCannotCreateCategory(String role) throws Exception {
        mvc.perform(post("/rest-api/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearerForRole(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Science\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(categories);
    }

    @Test
    void adminCanCreateCategory() throws Exception {
        mvc.perform(post("/rest-api/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearerForRole("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Science\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Science"));
        verify(categories).saveAndFlush(any(Category.class));
    }

    @Test
    void guestCannotListOrCreatePlaylists() throws Exception {
        mvc.perform(get("/rest-api/user/playlists").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/rest-api/user/playlists")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Listening\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(playlists);
    }

    @Test
    void listenerCanCreatePlaylist() throws Exception {
        when(playlists.create(eq("Listening"), any(Authentication.class)))
                .thenReturn(new PlaylistDto(51L, "Listening", List.of()));

        mvc.perform(post("/rest-api/user/playlists")
                        .header(HttpHeaders.AUTHORIZATION, bearerForRole("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Listening\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(51));
        verify(playlists).create(eq("Listening"), any(Authentication.class));
    }

    @Test
    void guestCannotReadOrSaveListeningProgress() throws Exception {
        mvc.perform(get("/rest-api/user/history").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/rest-api/user/progress/42").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/rest-api/user/progress/42").accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"positionMs\":1000}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(history);
    }

    @Test
    void authenticatedListenerCanReadHistoryAndSaveProgress() throws Exception {
        var listener = jwt().jwt(token -> token.subject("history-listener"))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
        var dto = new MaterialDto();
        dto.setId(42L);
        Instant listenedAt = Instant.parse("2026-12-16T10:00:00Z");
        when(history.getHistory(any(Authentication.class)))
                .thenReturn(List.of(new ListeningHistoryItemDto(dto, 13000L, listenedAt)));
        when(history.getProgress(eq(42L), any(Authentication.class)))
                .thenReturn(new ProgressDto(42L, 13000L, listenedAt));

        mvc.perform(get("/rest-api/user/history").with(listener))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].material.id").value(42))
                .andExpect(jsonPath("$[0].positionMs").value(13000));
        mvc.perform(get("/rest-api/user/progress/42").with(listener))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positionMs").value(13000));
        mvc.perform(put("/rest-api/user/progress/42").with(listener)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"positionMs\":14000}"))
                .andExpect(status().isNoContent());
        verify(history).saveProgress(eq(42L), eq(14000L), any(Authentication.class));
    }

    private String bearerForRole(String role) {
        String token = "test-token-" + role;
        when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("test-account")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build());
        return "Bearer " + token;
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
            mvc.perform(put("/rest-api/admin/users/user-id/roles/ADMIN").with(account))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/rest-api/admin/users/user-id/password").with(account)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"new-secret\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/rest-api/admin/users/user-id/stats").with(account)).andExpect(status().isForbidden());
            mvc.perform(get("/rest-api/admin/stats").with(account)).andExpect(status().isForbidden());
            mvc.perform(get("/rest-api/admin/metrics").with(account)).andExpect(status().isForbidden());
            mvc.perform(get("/rest-api/admin/metrics/http").with(account)).andExpect(status().isForbidden());
            mvc.perform(get("/rest-api/admin/metrics/series").with(account)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(keycloak, contentStatistics, metrics);
    }

    @Test
    void onlyAdminCanChooseAccountAndRole() throws Exception {
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        mvc.perform(put("/rest-api/admin/users/listener/roles/MODERATOR").with(admin))
                .andExpect(status().isNoContent());
        mvc.perform(put("/rest-api/admin/users/listener/roles/realm-admin").with(admin))
                .andExpect(status().isBadRequest());
        verify(keycloak).grantRole("listener", RoleEnum.MODERATOR);
        verifyNoMoreInteractions(keycloak);
    }

    @Test
    void selfServiceAlwaysGrantsAuthorToCurrentAccount() throws Exception {
        String path = "/rest-api/user/become-author";
        mvc.perform(put(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
        mvc.perform(put(path).with(oidcLogin().idToken(token -> token.subject("listener")))
                        .param("id", "other").param("role", "ADMIN"))
                .andExpect(status().isNoContent());
        mvc.perform(put(path).with(jwt().jwt(token -> token.subject("second"))))
                .andExpect(status().isNoContent());
        verify(keycloak).grantRole("listener", RoleEnum.AUTHOR);
        verify(keycloak).grantRole("second", RoleEnum.AUTHOR);
        verifyNoMoreInteractions(keycloak);
    }

    @Test
    void promotionUpdatesStatusAndAuthorAccessInTheSameBrowserSession() throws Exception {
        MockHttpSession session = listenerSession();
        mvc.perform(get("/rest-api/author/materials").session(session)).andExpect(status().isForbidden());

        mvc.perform(put("/rest-api/user/become-author").session(session)).andExpect(status().isNoContent());
        mvc.perform(put("/rest-api/user/become-author").session(session)).andExpect(status().isNoContent());
        mvc.perform(get("/rest-api/auth/status").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("AUTHOR"))
                .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.containsInAnyOrder("USER", "AUTHOR")));
        mvc.perform(get("/rest-api/author/materials").session(session)).andExpect(status().isOk());
        mvc.perform(get("/rest-api/admin/users").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void failedKeycloakGrantLeavesListenerSessionUnchanged() throws Exception {
        MockHttpSession session = listenerSession();
        doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY))
                .when(keycloak).grantRole("listener", RoleEnum.AUTHOR);

        mvc.perform(put("/rest-api/user/become-author").session(session)).andExpect(status().isBadGateway());
        mvc.perform(get("/rest-api/author/materials").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/rest-api/auth/status").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
    }

    private MockHttpSession listenerSession() throws Exception {
        var login = oidcLogin()
                .idToken(token -> token.subject("listener").claim("realm_access", Map.of("roles", List.of("USER"))))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
        var result = mvc.perform(get("/rest-api/auth/status").with(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER")).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void guestsCanViewButOnlyUsersCanLikeAndOnlyAuthorsCanReadStatistics() throws Exception {
        String path = "/rest-api/user/materials/7/like";
        mvc.perform(put("/rest-api/public/materials/7/views/4d10a2c2-9dc8-4bdb-9866-e7cc4c1a704a"))
                .andExpect(status().isNoContent());
        mvc.perform(put(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
        mvc.perform(delete(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
        for (String endpoint : List.of("views", "likes")) {
            mvc.perform(get("/rest-api/author/" + endpoint).with(jwt()))
                    .andExpect(status().isForbidden());
        }
        verify(engagement).recordView(eq(7L), any());
        verifyNoMoreInteractions(engagement);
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

    @Test
    void adminCanResetPasswordAndRevokeSessions() throws Exception {
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        mvc.perform(put("/rest-api/admin/users/user-id/password").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"new-secret\"}"))
                .andExpect(status().isNoContent());

        var order = inOrder(accountAccess, keycloak);
        order.verify(accountAccess).lock("user-id");
        order.verify(keycloak).resetPassword("user-id", "new-secret");
        order.verify(keycloak).logoutUser("user-id");
        order.verify(accountAccess).revokeSessions("user-id");
    }

    @Test
    void rejectsBlankPasswordBeforeCallingKeycloak() throws Exception {
        mvc.perform(put("/rest-api/admin/users/user-id/password")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"  \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(keycloak);
    }

    @Test
    void adminCanReadContentStatisticsAndMetrics() throws Exception {
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        when(contentStatistics.getTotalsForUser("user-id")).thenReturn(new ContentStatisticsDto(
                2, 1, 1, 0, 0, 2, 1, 256));
        when(metrics.getHttpMetrics(60)).thenReturn(new AdminMetricsService.HttpMetrics(60, 42.0,
                Map.of("200", 41.0, "404", 1.0)));

        mvc.perform(get("/rest-api/admin/users/user-id/stats").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.materialsTotal").value(2))
                .andExpect(jsonPath("$.uploadedBytes").value(256));
        mvc.perform(get("/rest-api/admin/metrics/http").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedRequests").value(42.0))
                .andExpect(jsonPath("$.requestsByStatus.404").value(1.0));
        verify(keycloak).requireUser("user-id");
    }

    private MockMultipartFile audio() {
        return new MockMultipartFile("file", "episode.mp3", "audio/mpeg", new byte[]{1, 2, 3});
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, AuthorController.class, PublicController.class, ModController.class,
            CategoryController.class, PlaylistController.class, AdminController.class, AuthController.class,
            AuthService.class, AccountAccessFilter.class, UserService.class, CurrentUserService.class,
            AdminMetricsController.class, UserController.class, AccountRoleController.class,
            MaterialEngagementController.class})
    static class TestConfig {
        @Bean MaterialService materialService() { return mock(MaterialService.class); }
        @Bean MaterialEngagementService engagementService() { return mock(MaterialEngagementService.class); }
        @Bean CatalogService catalogService() { return mock(CatalogService.class); }
        @Bean ModerationService moderationService() { return mock(ModerationService.class); }
        @Bean ComplainService complainService() { return mock(ComplainService.class); }
        @Bean CategoryRepository categoryRepository() { return mock(CategoryRepository.class); }
        @Bean PlaylistService playlistService() { return mock(PlaylistService.class); }
        @Bean KeycloakAdminService keycloakAdminService() { return mock(KeycloakAdminService.class); }
        @Bean TagService tagService() { return mock(TagService.class); }
        @Bean AppUserRepository appUserRepository() { return mock(AppUserRepository.class); }
        @Bean AccountAccessRepository accountAccessRepository() { return mock(AccountAccessRepository.class); }
        @Bean ContentStatisticsRepository contentStatisticsRepository() { return mock(ContentStatisticsRepository.class); }
        @Bean AdminMetricsService adminMetricsService() { return mock(AdminMetricsService.class); }
        @Bean ListeningHistoryService listeningHistoryService() { return mock(ListeningHistoryService.class); }
        @Bean SubtitleService subtitleService() { return mock(SubtitleService.class); }
        @Bean UserProfileService userProfileService() { return mock(UserProfileService.class); }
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
