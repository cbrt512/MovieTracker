package oto.movietracker.controllers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The own account: profile, password, deletion. */
class ProfileTest extends AbstractIntegrationTest {

    private static final String NEW_PASSWORD = "Other-password-2";

    @Test
    void guestsGet401() throws Exception {
        mockMvc.perform(put("/api/users/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/users/me/password")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void userChangesTheProfileAndTheOldTokenStillWorks() throws Exception {
        User user = createUser(Role.MODERATOR);
        String token = bearer(user);
        String newName = "new-" + user.getDisplayName();

        updateProfile(token, newName.toUpperCase() + "@example.com", newName, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newName + "@example.com"))
                .andExpect(jsonPath("$.displayName").value(newName))
                .andExpect(jsonPath("$.surname").value("Rossi"))
                .andExpect(jsonPath("$.country").value("IT"))
                .andExpect(jsonPath("$.role").value("MODERATOR"));

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newName + "@example.com"));
        login(newName + "@example.com", PASSWORD).andExpect(status().isOk());
        login(user.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void emailAndNameOfAnotherUserGive409() throws Exception {
        User user = createUser(Role.USER);
        User other = createUser(Role.USER);
        String token = bearer(user);

        updateProfile(token, other.getEmail().toUpperCase(), user.getDisplayName(), PASSWORD)
                .andExpect(status().isConflict());
        updateProfile(token, user.getEmail(), other.getDisplayName().toUpperCase()).andExpect(status().isConflict());

        assertThat(reload(user).getEmail()).isEqualTo(user.getEmail());
        assertThat(reload(user).getSurname()).isEqualTo("Test");
    }

    @Test
    void newEmailNeedsTheCurrentPassword() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);
        String newEmail = "new-" + user.getEmail();

        updateProfile(token, newEmail, "new-name")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A new email needs the current password"));
        updateProfile(token, newEmail, "new-name", "wrong-password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The current password is wrong"));

        User found = reload(user);
        assertThat(found.getEmail()).isEqualTo(user.getEmail());
        assertThat(found.getDisplayName()).isEqualTo(user.getDisplayName());
        assertThat(found.getSurname()).isEqualTo("Test");
    }

    /** Emails are saved in small letters, so capital letters alone are no change. */
    @Test
    void sameEmailInCapitalLettersNeedsNoPassword() throws Exception {
        User user = createUser(Role.USER);

        updateProfile(bearer(user), user.getEmail().toUpperCase(), user.getDisplayName())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(user.getEmail()));
    }

    @Test
    void spacesAroundTheDisplayNameDoNotCount() throws Exception {
        User user = createUser(Role.USER);
        User other = createUser(Role.USER);
        String token = bearer(user);

        updateProfile(token, user.getEmail(), other.getDisplayName() + " ").andExpect(status().isConflict());
        updateProfile(token, user.getEmail(), " " + user.getDisplayName() + " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value(user.getDisplayName()));
    }

    @Test
    void ownEmailAndNameAreNotAConflict() throws Exception {
        User user = createUser(Role.USER);
        String name = user.getDisplayName().toUpperCase();

        updateProfile(bearer(user), user.getEmail(), name)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value(name));
    }

    @Test
    void roleAndStatusInTheProfileAreIgnored() throws Exception {
        User user = createUser(Role.USER);

        send(bearer(user), "/api/users/me", """
                {"email": "%s", "displayName": "%s", "name": "Ada", "surname": "Rossi", "birthDate": "1990-01-01",
                 "role": "ADMIN", "active": false}""".formatted(user.getEmail(), user.getDisplayName()))
                .andExpect(status().isOk());

        assertThat(reload(user).getRole()).isEqualTo(Role.USER);
        assertThat(reload(user).isActive()).isTrue();
    }

    @Test
    void invalidProfileListsTheFields() throws Exception {
        send(bearer(createUser(Role.USER)), "/api/users/me", """
                {"email": "no-email", "displayName": "", "birthDate": "2990-01-01", "country": "Italy"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.displayName").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.birthDate").exists())
                .andExpect(jsonPath("$.errors.country").exists());
    }

    @Test
    void userChangesThePassword() throws Exception {
        User user = createUser(Role.USER);

        changePassword(bearer(user), PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        login(user.getEmail(), NEW_PASSWORD).andExpect(status().isOk());
        login(user.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
    }

    /** The last one has 8 to 72 characters, but more than 72 bytes. */
    @ParameterizedTest
    @CsvSource({
            "wrong-password,  Other-password-2",
            "Test-password-1, short",
            "Test-password-1, èèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèèè"
    })
    void wrongCurrentOrBadNewPasswordGives400(String current, String next) throws Exception {
        User user = createUser(Role.USER);

        changePassword(bearer(user), current, next).andExpect(status().isBadRequest());

        login(user.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void userDeletesTheAccount() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);

        deleteAccount(token, """
                {"currentPassword": "%s"}""".formatted(PASSWORD)).andExpect(status().isNoContent());

        assertThat(userRepository.existsById(user.getId())).isFalse();
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
        login(user.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void withoutTheRightPasswordTheAccountIsNotDeleted() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);

        mockMvc.perform(delete("/api/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
        deleteAccount(token, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        deleteAccount(token, """
                {"currentPassword": "wrong-password"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The current password is wrong"));

        assertThat(userRepository.existsById(user.getId())).isTrue();
        login(user.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    private ResultActions deleteAccount(String token, String body) throws Exception {
        return mockMvc.perform(delete("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** Without the current password: enough when the email stays the same. */
    private ResultActions updateProfile(String token, String email, String displayName) throws Exception {
        return send(token, "/api/users/me", """
                {"email": "%s", "displayName": "%s", "name": "Ada", "surname": "Rossi",
                 "birthDate": "1990-01-01", "country": "IT"}""".formatted(email, displayName));
    }

    private ResultActions updateProfile(String token, String email, String displayName, String currentPassword)
            throws Exception {
        return send(token, "/api/users/me", """
                {"email": "%s", "displayName": "%s", "name": "Ada", "surname": "Rossi",
                 "birthDate": "1990-01-01", "country": "IT", "currentPassword": "%s"}"""
                .formatted(email, displayName, currentPassword));
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return send(token, "/api/users/me/password", """
                {"currentPassword": "%s", "newPassword": "%s"}""".formatted(current, next));
    }

    private ResultActions send(String token, String path, String body) throws Exception {
        return mockMvc.perform(put(path)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private User reload(User user) {
        return userRepository.findById(user.getId()).orElseThrow();
    }
}
