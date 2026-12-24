package oto.movietracker.controllers;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.integrations.FakeApiServer;
import oto.movietracker.repositories.MediaRepository;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Only TMDB has a key here. The scores of OMDb are optional, so the title is saved, with a warning. */
class MissingOmdbKeyTest extends AbstractIntegrationTest {

    private static final FakeApiServer APIS = new FakeApiServer();

    @Autowired
    private MediaRepository mediaRepository;

    @DynamicPropertySource
    static void useTheFakeServer(DynamicPropertyRegistry registry) {
        registry.add("tmdb.base-url", () -> APIS.url() + "/tmdb");
        registry.add("tmdb.api-key", () -> "dummy-tmdb-key");
    }

    @AfterEach
    void deleteAll() {
        mediaRepository.deleteAll();
    }

    @Test
    void theTitleIsImportedWithAWarning() throws Exception {
        APIS.answer("/tmdb/movie/603", 200, "{\"id\": 603, \"imdb_id\": \"tt0133093\", \"title\": \"The Matrix\"}");

        mockMvc.perform(post("/api/media/imports")
                        .header(HttpHeaders.AUTHORIZATION, bearer(createUser(Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tmdbId\": 603, \"type\": \"MOVIE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.title").value("The Matrix"))
                .andExpect(jsonPath("$.media.criticRatings").isEmpty())
                .andExpect(jsonPath("$.warnings").value(contains(
                        "Critic scores not received: OMDb is not configured: its key is missing")));
    }
}
