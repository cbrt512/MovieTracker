package oto.movietracker.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The whole security chain, tried on two small endpoints that exist only in this test. */
@Import(SecurityTest.ProtectedController.class)
class SecurityTest extends AbstractIntegrationTest {

    private static final String FRONT_END = "http://localhost:3000";

    @Test
    void guestGets401WithOurBody() throws Exception {
        mockMvc.perform(get("/test/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("You must log in first"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/test/me"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void publicRoutesLetGuestsThrough() throws Exception {
        // 404 and not 401: the request passed the security chain, only the page does not exist
        mockMvc.perform(post("/api/auth/nothing-here")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/media/a/b/c")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/genres/a/b/c")).andExpect(status().isNotFound());
    }

    @Test
    void publicPathsAreOpenOnlyForReading() throws Exception {
        mockMvc.perform(post("/api/media/a/b/c")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void goodTokenMakesTheUserThePrincipal() throws Exception {
        User user = createUser(Role.USER);
        mockMvc.perform(get("/test/me").header(HttpHeaders.AUTHORIZATION, bearer(user)))
                .andExpect(status().isOk())
                .andExpect(content().string(user.getEmail()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Bearer ", "Bearer nonsense", "Basic YWRhOnB3"})
    void badHeaderGives401EvenOnAPublicRoute(String value) throws Exception {
        mockMvc.perform(get("/api/media/a/b/c").header(HttpHeaders.AUTHORIZATION, value))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void registerAndLoginIgnoreTheHeader() throws Exception {
        mockMvc.perform(post("/api/auth/nothing-here").header(HttpHeaders.AUTHORIZATION, "Bearer nonsense"))
                .andExpect(status().isNotFound());
    }

    @Test
    void tokenOfADisabledOrDeletedUserGives401() throws Exception {
        User user = createUser(Role.USER);
        String token = bearer(user);

        user.setActive(false);
        userRepository.save(user);
        mockMvc.perform(get("/test/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());

        userRepository.delete(user);
        mockMvc.perform(get("/test/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongRoleGives403WithOurBody() throws Exception {
        mockMvc.perform(get("/test/admin").header(HttpHeaders.AUTHORIZATION, bearer(createUser(Role.MODERATOR))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("You are not allowed to do this"))
                .andExpect(jsonPath("$.path").value("/test/admin"));
    }

    @Test
    void demotionWorksWithTheOldToken() throws Exception {
        User admin = createUser(Role.ADMIN);
        String token = bearer(admin);
        mockMvc.perform(get("/test/admin").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());

        admin.setRole(Role.USER);
        userRepository.save(admin);
        mockMvc.perform(get("/test/admin").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden());
    }

    @Test
    void preflightIsAnsweredOnlyForOurFrontEnd() throws Exception {
        mockMvc.perform(options("/test/me")
                        .header(HttpHeaders.ORIGIN, FRONT_END)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT_END));
        mockMvc.perform(options("/test/me")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    /** Without this header the browser would hide the 401 from the front end. */
    @Test
    void errorsAlsoCarryTheCorsHeader() throws Exception {
        mockMvc.perform(get("/test/me").header(HttpHeaders.ORIGIN, FRONT_END)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer nonsense"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT_END));
    }

    @RestController
    static class ProtectedController {

        @GetMapping("/test/me")
        String me(@AuthenticationPrincipal User user) {
            return user.getEmail();
        }

        @GetMapping("/test/admin")
        @PreAuthorize("hasAuthority('ADMIN')")
        String admin() {
            return "admin";
        }
    }
}
