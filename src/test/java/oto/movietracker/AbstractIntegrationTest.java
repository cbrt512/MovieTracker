package oto.movietracker;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.UserRepository;
import oto.movietracker.security.PasswordTools;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parent of the integration tests: the whole application on a real PostgreSQL.
 * The container starts once for the run; Testcontainers removes it at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "Test-password-1";

    /** Made once: BCrypt is slow on purpose, and all test users share the same password. */
    private static String passwordHash;

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected PasswordTools passwordTools;

    private final List<User> createdUsers = new ArrayList<>();

    @AfterEach
    void deleteCreatedUsers() {
        userRepository.deleteAll(createdUsers);
    }

    /** Saves a user with a random name, deleted again after the test. The password is {@link #PASSWORD}. */
    protected User createUser(Role role) {
        if (passwordHash == null) {
            passwordHash = passwordTools.hash(PASSWORD);
        }
        String name = "user-" + UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.save(new User(name + "@example.com", passwordHash, name, "Ada", "Test",
                LocalDate.of(1990, 1, 1), role));
        createdUsers.add(user);
        return user;
    }

    /** Value of the Authorization header for this user, with a token from a real login. */
    protected String bearer(User user) throws Exception {
        String answer = login(user.getEmail(), PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(answer, "$.accessToken");
        return "Bearer " + token;
    }

    protected ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }
}
