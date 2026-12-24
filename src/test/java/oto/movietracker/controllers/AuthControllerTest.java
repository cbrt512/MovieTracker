package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTest extends AbstractIntegrationTest {

    private static final String EMAIL = "grace@example.com";

    private static final String GRACE = """
            {"email": "Grace@Example.com", "password": "Test-password-1", "displayName": "Grace",
             "name": "Grace", "surname": "Hopper", "birthDate": "1990-12-09", "country": "IT", "bio": "Likes films",
             "role": "ADMIN", "active": false}""";

    @AfterEach
    void deleteGrace() {
        userRepository.findByEmail(EMAIL).ifPresent(userRepository::delete);
    }

    @Test
    void registerCreatesAUserAndIgnoresRoleAndStatus() throws Exception {
        String answer = register(GRACE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.displayName").value("Grace"))
                .andExpect(jsonPath("$.birthDate").value("1990-12-09"))
                .andExpect(jsonPath("$.country").value("IT"))
                .andExpect(jsonPath("$.bio").value("Likes films"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/users/me"))
                .andReturn().getResponse().getContentAsString();

        User saved = userRepository.findByEmail(EMAIL).orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getId()).isEqualTo(UUID.fromString(JsonPath.read(answer, "$.id")));
        assertThat(saved.getPassword()).startsWith("$2a$12$").doesNotContain("Test-password-1");
    }

    @Test
    void takenEmailOrDisplayNameGives409() throws Exception {
        register(GRACE).andExpect(status().isCreated());

        register(GRACE.replace("\"Grace\"", "\"Other\""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This email is already registered"));
        register(GRACE.replace("Grace@Example.com", "other@example.com").replace("\"Grace\"", "\"GRACE\""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This display name is already taken"));
    }

    @Test
    void spacesAroundTheDisplayNameDoNotCount() throws Exception {
        register(GRACE.replace("\"displayName\": \"Grace\"", "\"displayName\": \" Grace \""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayName").value("Grace"));

        register(GRACE.replace("Grace@Example.com", "other@example.com").replace("\"Grace\"", "\"Grace \""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This display name is already taken"));
    }

    @ParameterizedTest
    @CsvSource({
            "Grace@Example.com, not-an-email, email",
            "Test-password-1, short, password",
            "1990-12-09, 2990-12-09, birthDate",
            "IT, Italy, country"})
    void invalidFieldGives400AndItsName(String good, String bad, String field) throws Exception {
        register(GRACE.replace(good, bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors." + field).exists());
    }

    /** 40 characters pass the annotation, but they are 80 bytes: more than BCrypt can read. */
    @Test
    void passwordOverTheBytesOfBcryptGives400() throws Exception {
        register(GRACE.replace("Test-password-1", "è".repeat(40))).andExpect(status().isBadRequest());
        assertThat(userRepository.existsByEmail(EMAIL)).isFalse();
    }

    /** PostgreSQL cannot store the character NUL: the request is wrong, nothing conflicts. */
    @Test
    void textThatTheDatabaseRefusesGives400() throws Exception {
        register(GRACE.replace("\"Grace\"", "\"Grace\\u0000\"")).andExpect(status().isBadRequest());
        login("a\\u0000b", PASSWORD).andExpect(status().isBadRequest());
    }

    @Test
    void loginGivesATokenThatWorks() throws Exception {
        register(GRACE).andExpect(status().isCreated());

        String answer = login("GRACE@example.com", "Test-password-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600))
                .andReturn().getResponse().getContentAsString();

        // 404 and not 401: the token was accepted, only the page does not exist
        String token = JsonPath.read(answer, "$.accessToken");
        mockMvc.perform(get("/nothing-here").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownEmailAndWrongPasswordGiveTheSame401() throws Exception {
        User user = createUser(Role.USER);
        String message = "Wrong email or password";

        login("nobody@example.com", PASSWORD)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(message));
        login(user.getEmail(), "wrong-password")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(message));
        login(user.getEmail(), "x".repeat(100))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void disabledUserGets403OnlyWithTheRightPassword() throws Exception {
        User user = createUser(Role.USER);
        user.setActive(false);
        userRepository.save(user);

        login(user.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This account is disabled"));
        login(user.getEmail(), "wrong-password").andExpect(status().isUnauthorized());
    }

    private ResultActions register(String body) throws Exception {
        return mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
