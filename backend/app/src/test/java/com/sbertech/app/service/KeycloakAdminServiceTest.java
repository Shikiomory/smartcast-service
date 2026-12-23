package com.sbertech.app.service;

import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakAdminServiceTest {
    private static final String BASE = "http://localhost:8180";
    private static final String USERS = BASE + "/admin/realms/smartcast/users";
    private final KeycloakAdminService service = new KeycloakAdminService();
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "serverUrl", BASE);
        ReflectionTestUtils.setField(service, "realm", "smartcast");
        ReflectionTestUtils.setField(service, "clientId", "smartcast-admin");
        ReflectionTestUtils.setField(service, "clientSecret", "test-secret");
        server = MockRestServiceServer.bindTo((RestTemplate) ReflectionTestUtils.getField(service, "restTemplate"))
                .build();
        server.expect(requestTo(BASE + "/realms/smartcast/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"service-token\"}", MediaType.APPLICATION_JSON));
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void searchEncodesEmailAndReturnsStatusAndApplicationRoles() {
        server.expect(requestTo(USERS + "?first=3&max=10&search=alice%2Btest%40example.test"))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andRespond(withSuccess("""
                        [
                          {"id":"service-id","username":"service-account-smartcast-admin","enabled":true},
                          {"id":"user-id","username":"alice","email":"alice+test@example.test",
                           "firstName":"Alice","enabled":false}
                        ]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USERS + "/user-id/role-mappings/realm/composite"))
                .andRespond(withSuccess("""
                        [{"name":"AUTHOR"},{"name":"LISTENER"},{"name":"offline_access"}]
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.getUsers("alice+test@example.test", 3, 10))
                .containsExactly(new AdminUserDto("user-id", "alice", "alice+test@example.test",
                        "Alice", null, Set.of(RoleEnum.AUTHOR, RoleEnum.USER), true));
    }

    @Test
    void assignsOnlyTheSelectedRealmRoleWithoutReplacingOtherRoles() {
        expectUser("alice");
        server.expect(requestTo(BASE + "/admin/realms/smartcast/roles/AUTHOR"))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andRespond(withSuccess("""
                        {"id":"role-id","name":"AUTHOR","composite":false}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USERS + "/user-id/role-mappings/realm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(content().json("""
                        [{"id":"role-id","name":"AUTHOR"}]
                        """))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        service.grantRole("user-id", RoleEnum.AUTHOR);
    }

    @Test
    void serviceAccountsCannotReceiveApplicationRoles() {
        expectUser("service-account-smartcast-admin");
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.grantRole("user-id", RoleEnum.ADMIN))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void blockDisablesAccount() {
        expectUser("alice");
        server.expect(requestTo(USERS + "/user-id"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json("{\"enabled\":false}"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        service.setUserEnabled("user-id", false);
    }

    @Test
    void logoutEndsSessionsInKeycloak() {
        server.expect(requestTo(USERS + "/user-id/logout"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        service.logoutUser("user-id");
    }

    @Test
    void listenerListIncludesInheritedUserRoleAndPaginatesMatchingAccounts() {
        server.expect(requestTo(USERS + "?first=0&max=100"))
                .andRespond(withSuccess("""
                        [
                          {"id":"admin","username":"admin","enabled":true},
                          {"id":"first","username":"first","enabled":true},
                          {"id":"second","username":"second","enabled":true}
                        ]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USERS + "/admin/role-mappings/realm/composite"))
                .andRespond(withSuccess("[{\"name\":\"ADMIN\"}]", MediaType.APPLICATION_JSON));
        for (String id : List.of("first", "second")) {
            server.expect(requestTo(USERS + "/" + id + "/role-mappings/realm/composite"))
                    .andRespond(withSuccess("[{\"name\":\"USER\"}]", MediaType.APPLICATION_JSON));
        }

        assertThat(service.getUsersByRole(RoleEnum.USER, 1, 1))
                .extracting(AdminUserDto::id).containsExactly("second");
    }

    @Test
    void unblockEnablesAccount() {
        expectUser("alice");
        server.expect(requestTo(USERS + "/user-id"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json("{\"enabled\":true}"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        service.setUserEnabled("user-id", true);
    }

    @Test
    void serviceAccountCannotBeDisabled() {
        expectUser("service-account-smartcast-admin");

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.setUserEnabled("user-id", false))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void missingUserReturnsNotFound() {
        server.expect(requestTo(USERS + "/missing"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.setUserEnabled("missing", true))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void resetPasswordSetsTemporaryCredential() {
        expectUser("alice");
        server.expect(requestTo(USERS + "/user-id/reset-password"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(content().json("""
                        {"type":"password","value":"one-time-password","temporary":true}
                        """))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        service.resetPassword("user-id", "one-time-password");
    }

    @Test
    void keycloakPasswordPolicyRejectionReturnsBadRequest() {
        expectUser("alice");
        server.expect(requestTo(USERS + "/user-id/reset-password"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.resetPassword("user-id", "rejected-password"))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    private void expectUser(String username) {
        server.expect(requestTo(USERS + "/user-id")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"user-id\",\"username\":\"" + username + "\"}",
                        MediaType.APPLICATION_JSON));
    }
}
