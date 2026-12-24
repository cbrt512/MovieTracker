package oto.movietracker.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.MediaRepository;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The test profile has no keys. Without TMDB there is nothing to show or save, so the answer is 503. */
class MissingTmdbKeyTest extends AbstractIntegrationTest {

    private static final String MESSAGE = "TMDB is not configured: its key is missing";

    @Autowired
    private MediaRepository mediaRepository;

    @Test
    void searchImportAndRefreshGive503() throws Exception {
        String token = bearer(createUser(Role.ADMIN));
        Movie movie = new Movie("The Matrix");
        movie.setTmdbId(603);
        mediaRepository.save(movie);

        try {
            mockMvc.perform(get("/api/external-titles?query=matrix&type=MOVIE")
                            .header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value(MESSAGE));
            mockMvc.perform(post("/api/media/imports").header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"tmdbId\": 604, \"type\": \"MOVIE\"}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value(MESSAGE));
            mockMvc.perform(put("/api/media/" + movie.getId() + "/external-data")
                            .header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value(MESSAGE));
        } finally {
            mediaRepository.delete(movie);
        }
    }
}
