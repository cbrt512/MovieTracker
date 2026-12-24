package oto.movietracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import oto.movietracker.entities.enums.Role;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MovieTrackerApplicationTest extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Test
    void contextStartsOnPostgres18() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseMajorVersion()).isEqualTo(18);
        }
    }

    @Test
    void testsUseDummyValuesInsteadOfTheEnvFile() {
        // Booleans, so that a failure never prints the value
        assertThat("test".equals(environment.getProperty("DB_PASSWORD"))).isTrue();
        assertThat("".equals(environment.getProperty("TMDB_API_KEY"))).isTrue();
    }

    @Test
    void unknownUrlGives401ToGuestsAndOur404WithAToken() throws Exception {
        mockMvc.perform(get("/api/nothing-here"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/nothing-here").header("Authorization", bearer(createUser(Role.USER))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.message").value("No such endpoint"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/nothing-here"))
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.errors").isEmpty());
    }
}
