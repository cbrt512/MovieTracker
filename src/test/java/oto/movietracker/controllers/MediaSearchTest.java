package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The catalogue search, as a guest: each filter alone, all together and none, sort, pages, number of queries. */
class MediaSearchTest extends AbstractIntegrationTest {

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Genre crime;
    private Genre drama;

    @BeforeEach
    void createTitles() {
        crime = genreRepository.save(new Genre("Crime"));
        drama = genreRepository.save(new Genre("Drama"));
        save(new Movie("Heat"), LocalDate.of(1995, 12, 15), crime, drama);
        save(new Movie("100% Wolf"), LocalDate.of(2020, 5, 29));
        save(new Series("Dark", AiringStatus.ENDED), LocalDate.of(2017, 12, 1), crime);
        save(new Series("Heated Rivalry", AiringStatus.RUNNING), null, drama);
    }

    @AfterEach
    void deleteAll() {
        mediaRepository.deleteAll();
        genreRepository.deleteAll();
    }

    @Test
    void withoutFiltersAllTitlesComeBack() throws Exception {
        assertThat(find("")).containsExactlyInAnyOrder("Heat", "100% Wolf", "Dark", "Heated Rivalry");
    }

    @Test
    void eachFilterWorksAlone() throws Exception {
        assertThat(find("type=MOVIE")).containsExactlyInAnyOrder("Heat", "100% Wolf");
        assertThat(find("type=SERIES")).containsExactlyInAnyOrder("Dark", "Heated Rivalry");
        assertThat(find("title=hEAt")).containsExactlyInAnyOrder("Heat", "Heated Rivalry");
        assertThat(find("genreId=" + crime.getId())).containsExactlyInAnyOrder("Heat", "Dark");
        // Both days count, and a title without a date is not found
        assertThat(find("releasedFrom=2017-12-01")).containsExactlyInAnyOrder("Dark", "100% Wolf");
        assertThat(find("releasedTo=2017-12-01")).containsExactlyInAnyOrder("Dark", "Heat");
    }

    @Test
    void filtersWorkTogether() throws Exception {
        String genreAndDates = "&genreId=" + crime.getId() + "&releasedFrom=1990-01-01&releasedTo=2000-01-01";

        assertThat(find("type=MOVIE&title=heat" + genreAndDates)).containsExactly("Heat");
        assertThat(find("type=SERIES&title=heat" + genreAndDates)).isEmpty();
    }

    /** In LIKE, a percent sign would mean "any text". */
    @Test
    void percentSignIsANormalCharacter() throws Exception {
        mockMvc.perform(get("/api/media").param("title", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("100% Wolf"));
    }

    @Test
    void titlesAreSorted() throws Exception {
        // By title if the client does not ask for an order
        assertThat(find("")).containsExactly("100% Wolf", "Dark", "Heat", "Heated Rivalry");
        assertThat(find("sort=title")).containsExactly("100% Wolf", "Dark", "Heat", "Heated Rivalry");
        assertThat(find("sort=createdAt,desc")).containsExactly("Heated Rivalry", "Dark", "100% Wolf", "Heat");
        assertThat(find("releasedFrom=1900-01-01&sort=releaseDate")).containsExactly("Heat", "Dark", "100% Wolf");
    }

    /** By itself PostgreSQL puts empty values first in a descending sort. */
    @Test
    void titlesWithoutADateComeLast() throws Exception {
        assertThat(find("sort=releaseDate,desc")).containsExactly("100% Wolf", "Dark", "Heat", "Heated Rivalry");
        assertThat(find("sort=releaseDate")).containsExactly("Heat", "Dark", "100% Wolf", "Heated Rivalry");
    }

    @Test
    void pageShowsTheSummaryOfATitle() throws Exception {
        mockMvc.perform(get("/api/media?page=1&size=2&sort=title"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").isNotEmpty())
                .andExpect(jsonPath("$.content[0].type").value("MOVIE"))
                .andExpect(jsonPath("$.content[0].title").value("Heat"))
                .andExpect(jsonPath("$.content[0].releaseDate").value("1995-12-15"))
                .andExpect(jsonPath("$.content[0].genres[0].name").value("Crime"))
                .andExpect(jsonPath("$.content[0].genres[1].name").value("Drama"))
                .andExpect(jsonPath("$.content[0].overview").doesNotExist())
                .andExpect(jsonPath("$.content[1].type").value("SERIES"))
                .andExpect(jsonPath("$.pageNumber").value(1))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sort=overview", "sort=genres.name", "type=BOOK", "genreId=1", "releasedFrom=yesterday",
            "releasedTo=2026-02-30", "releasedFrom=%2B999999999-01-01", "title=a%00b", "page=2147483647"})
    void badParametersGive400(String query) throws Exception {
        mockMvc.perform(get(URI.create("/api/media?" + query))).andExpect(status().isBadRequest());
    }

    /**
     * No N+1 problem: a full page needs three queries (titles, their number, their genres), however many titles it has.
     */
    @Test
    void numberOfQueriesDoesNotGrowWithThePage() throws Exception {
        for (int i = 0; i < 30; i++) {
            Series series = new Series("Copy " + i, AiringStatus.ENDED);
            series.addSeason(new Season(1, 10));
            save(series, null, crime, drama);
        }

        assertThat(countQueries("/api/media?size=2")).isEqualTo(3);
        assertThat(countQueries("/api/media?size=30")).isEqualTo(3);
    }

    private long countQueries(String url) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            mockMvc.perform(get(url)).andExpect(status().isOk());
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private List<String> find(String query) throws Exception {
        String answer = mockMvc.perform(get("/api/media?" + query))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.content[*].title");
    }

    private void save(Media media, LocalDate releaseDate, Genre... genres) {
        media.setReleaseDate(releaseDate);
        media.getGenres().addAll(List.of(genres));
        mediaRepository.save(media);
    }
}
