package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GenreControllerTest extends AbstractIntegrationTest {

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private MediaRepository mediaRepository;

    private String token;
    private Genre crime;
    private Genre drama;

    @BeforeEach
    void createGenres() throws Exception {
        token = bearer(createUser(Role.ADMIN));
        crime = genreRepository.save(new Genre("Crime"));
        drama = genreRepository.save(new Genre("Drama"));
    }

    @AfterEach
    void deleteAll() {
        mediaRepository.deleteAll();
        genreRepository.deleteAll();
    }

    @Test
    void guestSeesGenresByNameWithTheirNumberOfTitles() throws Exception {
        saveWithGenres(new Movie("Heat"), crime, drama);
        saveWithGenres(new Series("Dark", AiringStatus.ENDED), crime);
        genreRepository.save(new Genre("Comedy"));

        String answer = mockMvc.perform(get("/api/genres"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(answer, "$[*].name")).containsExactly("Comedy", "Crime", "Drama");
        assertThat(JsonPath.<List<Integer>>read(answer, "$[*].mediaCount")).containsExactly(0, 2, 1);
    }

    @Test
    void adminCreatesAGenre() throws Exception {
        String answer = send(post("/api/genres"), "Western")
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/genres/")))
                .andExpect(jsonPath("$.name").value("Western"))
                .andReturn().getResponse().getContentAsString();

        UUID id = UUID.fromString(JsonPath.read(answer, "$.id"));
        assertThat(genreRepository.findById(id).orElseThrow().getName()).isEqualTo("Western");
    }

    @Test
    void nameMustBeNewWhateverTheCase() throws Exception {
        send(post("/api/genres"), "dRAMA").andExpect(status().isConflict());
        send(put("/api/genres/" + crime.getId()), "drama").andExpect(status().isConflict());
        // Spaces around the name do not make it a new one
        send(post("/api/genres"), "Drama ").andExpect(status().isConflict());
        send(put("/api/genres/" + crime.getId()), " drama").andExpect(status().isConflict());
    }

    /** Two requests at once can both pass the check of the service: then only the database is left. */
    @Test
    void databaseRefusesTheSameNameInOtherCase() {
        assertThatThrownBy(() -> genreRepository.saveAndFlush(new Genre("dRAMA")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nameMustBeValid() throws Exception {
        send(post("/api/genres"), " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").isNotEmpty());
        send(post("/api/genres"), "x".repeat(51)).andExpect(status().isBadRequest());
        send(put("/api/genres/" + crime.getId()), "").andExpect(status().isBadRequest());
    }

    @Test
    void adminRenamesAGenre() throws Exception {
        send(put("/api/genres/" + crime.getId()), "Thriller")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(crime.getId().toString()))
                .andExpect(jsonPath("$.name").value("Thriller"));
        assertThat(genreRepository.findById(crime.getId()).orElseThrow().getName()).isEqualTo("Thriller");

        // Only upper and lower case change: the own name is no conflict
        send(put("/api/genres/" + crime.getId()), "THRILLER").andExpect(status().isOk());
    }

    @Test
    void onlyAnUnusedGenreCanBeDeleted() throws Exception {
        saveWithGenres(new Movie("Heat"), crime);

        deleteGenre(crime.getId()).andExpect(status().isConflict());
        deleteGenre(drama.getId()).andExpect(status().isNoContent());

        assertThat(genreRepository.existsById(crime.getId())).isTrue();
        assertThat(genreRepository.existsById(drama.getId())).isFalse();
    }

    @Test
    void unknownGenreGives404() throws Exception {
        send(put("/api/genres/" + UUID.randomUUID()), "Western").andExpect(status().isNotFound());
        deleteGenre(UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"USER", "MODERATOR"})
    void othersCannotChangeGenres(Role role) throws Exception {
        token = bearer(createUser(role));

        send(post("/api/genres"), "Western").andExpect(status().isForbidden());
        send(put("/api/genres/" + crime.getId()), "Western").andExpect(status().isForbidden());
        deleteGenre(crime.getId()).andExpect(status().isForbidden());
    }

    @Test
    void guestCannotChangeGenres() throws Exception {
        mockMvc.perform(post("/api/genres").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Western\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/genres/" + crime.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Western\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/genres/" + crime.getId())).andExpect(status().isUnauthorized());
    }

    private void saveWithGenres(Media media, Genre... genres) {
        media.getGenres().addAll(List.of(genres));
        mediaRepository.save(media);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String name) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\"}".formatted(name)));
    }

    private ResultActions deleteGenre(UUID id) throws Exception {
        return mockMvc.perform(delete("/api/genres/" + id).header(HttpHeaders.AUTHORIZATION, token));
    }
}
