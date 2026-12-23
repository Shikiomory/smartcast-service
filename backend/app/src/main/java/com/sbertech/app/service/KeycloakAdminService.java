package com.sbertech.app.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.sbertech.core.RoleEnum;
import com.sbertech.core.dto.AdminUserDto;
import com.sbertech.core.dto.RegisterRequestDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class KeycloakAdminService {
    private static final int KEYCLOAK_PAGE_SIZE = 100;

    @Value("${keycloak.admin.server-url}")
    private String serverUrl;

    @Value("${keycloak.admin.realm}")
    private String realm;

    @Value("${keycloak.admin.client-id}")
    private String clientId;

    @Value("${keycloak.admin.client-secret}")
    private String clientSecret;

    private final RestTemplate restTemplate;

    public KeycloakAdminService() {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        restTemplate = new RestTemplate(requestFactory);
    }

    public List<AdminUserDto> getUsers(String search, int offset, int limit) {
        var uri = userPage(offset, limit, "users");
        URI target = search.isEmpty()
                ? uri.build().encode().toUri()
                : uri.queryParam("search", "{search}").encode().buildAndExpand(search).toUri();
        return readUsers(target);
    }

    public List<AdminUserDto> getUsersByRole(RoleEnum role, int offset, int limit) {
        if (role == RoleEnum.USER) {
            return getListeners(offset, limit);
        }
        return readUsers(userPage(offset, limit, "roles", role.name(), "users").build().encode().toUri());
    }

    private List<AdminUserDto> getListeners(int offset, int limit) {
        HttpHeaders headers = adminHeaders();
        List<AdminUserDto> page = new ArrayList<>();
        int skipped = 0;
        // Keycloak's role members endpoint does not include users who inherit USER via the default role.
        for (int first = 0; ; first += KEYCLOAK_PAGE_SIZE) {
            var uri = userPage(first, KEYCLOAK_PAGE_SIZE, "users").build().encode().toUri();
            KeycloakUser[] users = readUserPage(uri, headers);
            for (KeycloakUser user : users) {
                if (isServiceAccount(user)) {
                    continue;
                }
                AdminUserDto account = toAdminUser(user, headers);
                if (account.roles().contains(RoleEnum.USER) && skipped++ >= offset) {
                    page.add(account);
                    if (page.size() == limit) {
                        return page;
                    }
                }
            }
            if (users.length < KEYCLOAK_PAGE_SIZE) {
                return page;
            }
        }
    }

    public void setUserEnabled(String id, boolean enabled) {
        HttpHeaders headers = adminHeaders();
        requireUser(id, headers);

        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            restTemplate.exchange(adminUri("users", id), HttpMethod.PUT,
                    new HttpEntity<>(Map.of("enabled", enabled), headers), Void.class);
        } catch (HttpClientErrorException.NotFound error) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден", error);
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
    }

    public void requireUser(String id) {
        requireUser(id, adminHeaders());
    }

    public void grantRole(String id, RoleEnum role) {
        HttpHeaders headers = adminHeaders();
        requireUser(id, headers);
        KeycloakRole mapping;
        try {
            mapping = restTemplate.exchange(adminUri("roles", role.name()), HttpMethod.GET,
                    new HttpEntity<>(headers), KeycloakRole.class).getBody();
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
        if (mapping == null || mapping.id() == null || !role.name().equals(mapping.name())) {
            throw keycloakFailure(null);
        }

        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            restTemplate.exchange(adminUri("users", id, "role-mappings", "realm"), HttpMethod.POST,
                    new HttpEntity<>(List.of(mapping), headers), Void.class);
        } catch (HttpClientErrorException.NotFound error) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден", error);
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
    }

    private void requireUser(String id, HttpHeaders headers) {
        if (isServiceAccount(readUser(id, headers))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Операция недоступна для сервисного аккаунта");
        }
    }

    public void resetPassword(String id, String password) {
        HttpHeaders headers = adminHeaders();
        requireUser(id, headers);
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            restTemplate.exchange(adminUri("users", id, "reset-password"), HttpMethod.PUT,
                    new HttpEntity<>(new TemporaryPassword("password", password, true), headers), Void.class);
        } catch (HttpClientErrorException.NotFound error) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден");
        } catch (HttpClientErrorException.BadRequest error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keycloak отклонил пароль");
        } catch (RestClientException error) {
            throw keycloakFailure(null);
        }
    }

    private record TemporaryPassword(String type, String value, boolean temporary) {
        @Override
        public String toString() {
            return "TemporaryPassword";
        }
    }

    public void logoutUser(String id) {
        HttpHeaders headers = adminHeaders();
        try {
            restTemplate.exchange(adminUri("users", id, "logout"), HttpMethod.POST,
                    new HttpEntity<>(headers), Void.class);
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
    }

    private List<AdminUserDto> readUsers(URI uri) {
        HttpHeaders headers = adminHeaders();
        return Arrays.stream(readUserPage(uri, headers))
                .filter(user -> !isServiceAccount(user))
                .map(user -> toAdminUser(user, headers))
                .toList();
    }

    private KeycloakUser[] readUserPage(URI uri, HttpHeaders headers) {
        try {
            KeycloakUser[] users = restTemplate.exchange(uri, HttpMethod.GET,
                    new HttpEntity<>(headers), KeycloakUser[].class).getBody();
            if (users == null) {
                throw keycloakFailure(null);
            }
            return users;
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
    }

    private AdminUserDto toAdminUser(KeycloakUser user, HttpHeaders headers) {
        try {
            return new AdminUserDto(user.id(), user.username(), user.email(), user.firstName(), user.lastName(),
                    readRoles(user.id(), headers), Boolean.FALSE.equals(user.enabled()));
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
    }

    private KeycloakUser readUser(String id, HttpHeaders headers) {
        try {
            KeycloakUser user = restTemplate.exchange(adminUri("users", id), HttpMethod.GET,
                    new HttpEntity<>(headers), KeycloakUser.class).getBody();
            if (user == null) {
                throw keycloakFailure(null);
            }
            return user;
        } catch (HttpClientErrorException.NotFound error) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден", error);
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
    }

    private Set<RoleEnum> readRoles(String userId, HttpHeaders headers) {
        KeycloakRole[] roles = restTemplate.exchange(
                adminUri("users", userId, "role-mappings", "realm", "composite"), HttpMethod.GET,
                new HttpEntity<>(headers), KeycloakRole[].class).getBody();
        if (roles == null) {
            throw keycloakFailure(null);
        }
        Set<String> names = Arrays.stream(roles).map(KeycloakRole::name).collect(Collectors.toSet());
        if (names.contains("LISTENER")) {
            names.add(RoleEnum.USER.name());
        }
        return Arrays.stream(RoleEnum.values()).filter(role -> names.contains(role.name()))
                .collect(Collectors.toUnmodifiableSet());
    }

    private boolean isServiceAccount(KeycloakUser user) {
        return user.serviceAccountClientId() != null
                || ("service-account-" + clientId).equals(user.username());
    }

    private HttpHeaders adminHeaders() {
        var headers = new HttpHeaders();
        try {
            headers.setBearerAuth(getAdminToken());
        } catch (RestClientException error) {
            throw keycloakFailure(error);
        }
        return headers;
    }

    private UriComponentsBuilder userPage(int offset, int limit, String... path) {
        return adminPath(path).queryParam("first", offset).queryParam("max", limit);
    }

    private URI adminUri(String... path) {
        return adminPath(path).build().encode().toUri();
    }

    private UriComponentsBuilder adminPath(String... path) {
        return UriComponentsBuilder.fromUriString(serverUrl)
                .pathSegment("admin", "realms", realm)
                .pathSegment(path);
    }

    private ResponseStatusException keycloakFailure(Throwable cause) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Ошибка при обращении к Keycloak", cause);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record KeycloakUser(String id, String username, String email, String firstName, String lastName,
                                Boolean enabled, String serviceAccountClientId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record KeycloakRole(String id, String name) {}

    /*  админский токен  */
    private String getAdminToken() {
        String url = serverUrl + "/realms/" + realm + "/protocol/openid-connect/token";

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "client_credentials");
        body.add("client_id", clientId);
        body.add("client_secret", clientSecret);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

        if (response.getBody() == null || !response.getBody().containsKey("access_token")) {
            throw keycloakFailure(null);
        }

        return (String) response.getBody().get("access_token");
    }

    /* создание пользорвателя */
    public String createUser(RegisterRequestDto request) {
        String token = getAdminToken();
        String url = serverUrl + "/admin/realms/" + realm + "/users";

        Map<String, Object> userRepresentation = Map.of(
                "username", request.getUsername(),
                "email", request.getEmail(),
                "firstName", request.getFirstName(),
                "lastName", request.getLastName(),
                "enabled", true,
                "emailVerified", true,
                "credentials", List.of(Map.of(
                        "type", "password",
                        "value", request.getPassword(),
                        "temporary", false
                ))
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(userRepresentation, headers);

        ResponseEntity<Void> response = restTemplate.postForEntity(url, entity, Void.class);

        if (response.getStatusCode() != HttpStatus.CREATED) {
            throw new RuntimeException("Не удалось создать пользователя в Keycloak: " + response.getStatusCode());
        }

        String location = response.getHeaders().getFirst("Location");
        return location != null ? location.substring(location.lastIndexOf('/') + 1) : null;
    }
}
