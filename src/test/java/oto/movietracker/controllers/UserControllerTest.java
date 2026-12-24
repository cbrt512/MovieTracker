package oto.movietracker.controllers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerTest extends AbstractIntegrationTest {

    @Test
    void meReturnsTheOwnAccountWithoutThePassword() throws Exception {
        User user = createUser(Role.USER);

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.email").value(user.getEmail()))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void guestsGet401() throws Exception {
        UUID id = createUser(Role.USER).getId();

        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/users/{id}/role", id)).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/users/{id}/status", id)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"USER", "MODERATOR"})
    void onlyAdminsChangeRoleAndStatus(Role role) throws Exception {
        User user = createUser(role);
        String token = bearer(user);

        change(token, user.getId(), "role", "{\"role\": \"ADMIN\"}").andExpect(status().isForbidden());
        change(token, user.getId(), "status", "{\"active\": false}").andExpect(status().isForbidden());

        User found = reload(user);
        assertThat(found.getRole()).isEqualTo(role);
        assertThat(found.isActive()).isTrue();
    }

    @Test
    void adminPromotesAUser() throws Exception {
        User user = createUser(Role.USER);

        change(bearer(createUser(Role.ADMIN)), user.getId(), "role", "{\"role\": \"MODERATOR\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.role").value("MODERATOR"));

        assertThat(reload(user).getRole()).isEqualTo(Role.MODERATOR);
    }

    @Test
    void adminDisablesAndEnablesAUser() throws Exception {
        String adminToken = bearer(createUser(Role.ADMIN));
        User user = createUser(Role.USER);
        String userToken = bearer(user);

        change(adminToken, user.getId(), "status", "{\"active\": false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        login(user.getEmail(), PASSWORD).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isUnauthorized());

        change(adminToken, user.getId(), "status", "{\"active\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        login(user.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "role   | {}",
            "role   | {\"role\": \"KING\"}",
            "role   | {\"role\": 2}",
            "role   | {\"role\": \"2\"}",
            "status | {}",
            "status | {\"active\": 0}",
            "status | {\"active\": \"maybe\"}"
    })
    void badBodyGives400(String field, String body) throws Exception {
        User user = createUser(Role.USER);

        change(bearer(createUser(Role.ADMIN)), user.getId(), field, body).andExpect(status().isBadRequest());

        assertThat(reload(user).isActive()).isTrue();
        assertThat(reload(user).getRole()).isEqualTo(Role.USER);
    }

    @Test
    void unknownUserGives404AndABadIdGives400() throws Exception {
        String token = bearer(createUser(Role.ADMIN));

        change(token, UUID.randomUUID(), "role", "{\"role\": \"USER\"}").andExpect(status().isNotFound());
        change(token, UUID.randomUUID(), "status", "{\"active\": true}").andExpect(status().isNotFound());
        change(token, "not-an-id", "role", "{\"role\": \"USER\"}").andExpect(status().isBadRequest());
    }

    private ResultActions change(String token, Object id, String field, String body) throws Exception {
        return mockMvc.perform(patch("/api/users/{id}/{field}", id, field)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private User reload(User user) {
        return userRepository.findById(user.getId()).orElseThrow();
    }
}
