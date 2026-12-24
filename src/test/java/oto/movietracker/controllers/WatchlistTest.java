package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.WatchlistItemRepository;
import oto.movietracker.repositories.WatchlistRepository;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lists and their items: who may read and change them, the progress in a series, the bulk update. */
class WatchlistTest extends AbstractIntegrationTest {

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private WatchlistRepository watchlistRepository;

    @Autowired
    private WatchlistItemRepository itemRepository;

    private User owner;
    private String ownerToken;
    private String otherToken;
    private Media movie;
    private Media series;

    @BeforeEach
    void createUsersAndTitles() throws Exception {
        owner = createUser(Role.USER);
        ownerToken = bearer(owner);
        otherToken = bearer(createUser(Role.USER));
        movie = mediaRepository.save(new Movie("Heat"));
        Series dark = new Series("Dark", AiringStatus.ENDED);
        dark.addSeason(new Season(1, 10));
        dark.addSeason(new Season(2, 8));
        series = mediaRepository.save(dark);
    }

    @AfterEach
    void deleteTitles() {
        mediaRepository.deleteAll();
    }

    // The lists

    @Test
    void ownerCreatesChangesAndDeletesAList() throws Exception {
        String answer = send(HttpMethod.POST, "/api/watchlists", ownerToken, """
                {"name": " Crime ", "description": "Dark ones", "isPublic": true}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Crime"))
                .andExpect(jsonPath("$.isPublic").value(true))
                .andExpect(jsonPath("$.itemCount").value(0))
                .andReturn().getResponse().getContentAsString();
        String list = "/api/watchlists/" + JsonPath.read(answer, "$.id");
        addItem(list, movie, "PLANNED");

        // Its own name is no conflict, and the missing description becomes empty
        send(HttpMethod.PUT, list, ownerToken, """
                {"name": "Crime", "isPublic": false}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(nullValue()))
                .andExpect(jsonPath("$.isPublic").value(false))
                .andExpect(jsonPath("$.itemCount").value(1));

        send(HttpMethod.DELETE, list, ownerToken, null).andExpect(status().isNoContent());
        send(HttpMethod.GET, list, ownerToken, null).andExpect(status().isNotFound());
        assertThat(itemRepository.count()).isZero();
        assertThat(mediaRepository.existsById(movie.getId())).isTrue();
    }

    @Test
    void ownListsHaveTheirCounts() throws Exception {
        String full = createList("B full", false);
        createList("A empty", true);
        addItem(full, movie, "PLANNED");
        addItem(full, series, "WATCHING");

        send(HttpMethod.GET, "/api/watchlists", ownerToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("A empty", "B full")))
                .andExpect(jsonPath("$[*].itemCount", contains(0, 2)))
                .andExpect(jsonPath("$[*].isPublic", contains(true, false)));
        // Not even the public list of somebody else
        send(HttpMethod.GET, "/api/watchlists", otherToken, null)
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aNameIsUsedOnceByEachUser() throws Exception {
        createList("Crime", false);
        String second = createList("Drama", false);
        String crime = """
                {"name": "Crime", "isPublic": false}""";

        send(HttpMethod.POST, "/api/watchlists", ownerToken, crime).andExpect(status().isConflict());
        send(HttpMethod.PUT, second, ownerToken, crime).andExpect(status().isConflict());
        send(HttpMethod.POST, "/api/watchlists", otherToken, crime).andExpect(status().isCreated());
    }

    @Test
    void wrongListGives400WithTheFields() throws Exception {
        send(HttpMethod.POST, "/api/watchlists", ownerToken, """
                {"name": "  "}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.isPublic").exists());
    }

    // Who may do what

    @Test
    void withoutATokenEverythingIs401() throws Exception {
        String list = createList("Public", true);
        String item = addItem(list, movie, "PLANNED");

        mockMvc.perform(request(HttpMethod.GET, "/api/watchlists")).andExpect(status().isUnauthorized());
        mockMvc.perform(request(HttpMethod.POST, "/api/watchlists")).andExpect(status().isUnauthorized());
        for (HttpMethod method : new HttpMethod[]{HttpMethod.GET, HttpMethod.PUT, HttpMethod.DELETE}) {
            mockMvc.perform(request(method, list)).andExpect(status().isUnauthorized());
        }
        for (HttpMethod method : new HttpMethod[]{HttpMethod.GET, HttpMethod.POST, HttpMethod.PATCH}) {
            mockMvc.perform(request(method, list + "/items")).andExpect(status().isUnauthorized());
        }
        for (HttpMethod method : new HttpMethod[]{HttpMethod.PUT, HttpMethod.DELETE}) {
            mockMvc.perform(request(method, item)).andExpect(status().isUnauthorized());
        }
    }

    /** Not even an admin sees a private list. */
    @Test
    void privateListOfAnotherUserGives404() throws Exception {
        String list = createList("Private", false);
        String adminToken = bearer(createUser(Role.ADMIN));

        for (String token : new String[]{otherToken, adminToken}) {
            send(HttpMethod.GET, list, token, null).andExpect(status().isNotFound());
            send(HttpMethod.GET, list + "/items", token, null).andExpect(status().isNotFound());
        }
    }

    @Test
    void othersCanReadAPublicListButNotChangeIt() throws Exception {
        String list = createList("Public", true);
        String item = addItem(list, movie, "PLANNED");

        send(HttpMethod.GET, list, otherToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(1));
        send(HttpMethod.GET, list + "/items", otherToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].media.title").value("Heat"));

        send(HttpMethod.PUT, list, otherToken, """
                {"name": "Mine now", "isPublic": true}""").andExpect(status().isNotFound());
        send(HttpMethod.DELETE, list, otherToken, null).andExpect(status().isNotFound());
        send(HttpMethod.POST, list + "/items", otherToken, newItem(series, "PLANNED"))
                .andExpect(status().isNotFound());
        send(HttpMethod.PUT, item, otherToken, """
                {"status": "DROPPED"}""").andExpect(status().isNotFound());
        send(HttpMethod.PATCH, list + "/items", otherToken, bulk("PLANNED", "DROPPED"))
                .andExpect(status().isNotFound());
        send(HttpMethod.DELETE, item, otherToken, null).andExpect(status().isNotFound());

        send(HttpMethod.GET, list + "/items", ownerToken, null)
                .andExpect(jsonPath("$.content[0].status").value("PLANNED"));
    }

    // The items

    @Test
    void aTitleIsInOnlyOneListOfAUser() throws Exception {
        String first = createList("First", false);
        String second = createList("Second", false);
        addItem(first, movie, "PLANNED");

        send(HttpMethod.POST, first + "/items", ownerToken, newItem(movie, "PLANNED"))
                .andExpect(status().isConflict());
        send(HttpMethod.POST, second + "/items", ownerToken, newItem(movie, "PLANNED"))
                .andExpect(status().isConflict());

        // Another user has his own lists
        String answer = send(HttpMethod.POST, "/api/watchlists", otherToken, """
                {"name": "First", "isPublic": false}""").andReturn().getResponse().getContentAsString();
        send(HttpMethod.POST, "/api/watchlists/" + JsonPath.read(answer, "$.id") + "/items", otherToken,
                newItem(movie, "PLANNED")).andExpect(status().isCreated());
    }

    @Test
    void unknownTitleOrItemGives404() throws Exception {
        String list = createList("First", false);
        String otherList = createList("Second", false);
        String item = addItem(list, movie, "PLANNED");
        String itemInTheWrongList = otherList + item.substring(list.length());

        send(HttpMethod.POST, list + "/items", ownerToken, """
                {"mediaId": "%s", "status": "PLANNED"}""".formatted(UUID.randomUUID()))
                .andExpect(status().isNotFound());
        send(HttpMethod.DELETE, itemInTheWrongList, ownerToken, null).andExpect(status().isNotFound());

        send(HttpMethod.DELETE, item, ownerToken, null).andExpect(status().isNoContent());
        send(HttpMethod.DELETE, item, ownerToken, null).andExpect(status().isNotFound());
    }

    @Test
    void itemsAreFilteredSortedAndPaged() throws Exception {
        String list = createList("All", false);
        addItem(list, movie, "WATCHING");
        addItem(list, series, "PLANNED");

        send(HttpMethod.GET, list + "/items?sort=addedAt,desc&size=1", ownerToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.content[*].media.title", contains("Dark")));
        send(HttpMethod.GET, list + "/items?sort=status", ownerToken, null)
                .andExpect(jsonPath("$.content[*].status", contains("PLANNED", "WATCHING")));
        send(HttpMethod.GET, list + "/items?status=WATCHING", ownerToken, null)
                .andExpect(jsonPath("$.content[*].media.title", contains("Heat")));
        send(HttpMethod.GET, list + "/items?sort=note", ownerToken, null).andExpect(status().isBadRequest());
        send(HttpMethod.GET, list + "/items?status=SEEN", ownerToken, null).andExpect(status().isBadRequest());
    }

    @Test
    void progressInASeries() throws Exception {
        String item = addItem(createList("Series", false), series, "PLANNED");

        send(HttpMethod.PUT, item, ownerToken, """
                {"status": "WATCHING", "currentSeason": 2, "currentEpisode": 8, "note": "Great"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WATCHING"))
                .andExpect(jsonPath("$.currentSeason").value(2))
                .andExpect(jsonPath("$.currentEpisode").value(8))
                .andExpect(jsonPath("$.note").value("Great"));
        // PUT replaces everything
        send(HttpMethod.PUT, item, ownerToken, """
                {"status": "WATCHING"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentSeason").value(nullValue()))
                .andExpect(jsonPath("$.note").value(nullValue()));
    }

    /** Season 2 has 8 episodes, and there is no season 3. */
    @ParameterizedTest
    @ValueSource(strings = {
            "\"currentSeason\": 2, \"currentEpisode\": 9",
            "\"currentSeason\": 3",
            "\"currentEpisode\": 1",
            "\"currentSeason\": 0"
    })
    void impossibleProgressGives400(String progress) throws Exception {
        String item = addItem(createList("Series", false), series, "PLANNED");

        send(HttpMethod.PUT, item, ownerToken, "{\"status\": \"WATCHING\", " + progress + "}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void aMovieHasNoProgress() throws Exception {
        String item = addItem(createList("Movies", false), movie, "PLANNED");

        send(HttpMethod.PUT, item, ownerToken, """
                {"status": "WATCHING", "currentSeason": 1}""").andExpect(status().isBadRequest());
    }

    @Test
    void onlyACompletedTitleHasAFinishTime() throws Exception {
        String item = addItem(createList("Movies", false), movie, "PLANNED");
        String completed = "{\"status\": \"COMPLETED\"}";
        UUID itemId = UUID.fromString(item.substring(item.lastIndexOf('/') + 1));

        send(HttpMethod.PUT, item, ownerToken, completed).andExpect(jsonPath("$.finishedAt").isNotEmpty());
        var firstTime = itemRepository.findById(itemId).orElseThrow().getFinishedAt();
        send(HttpMethod.PUT, item, ownerToken, completed).andExpect(status().isOk());
        assertThat(itemRepository.findById(itemId).orElseThrow().getFinishedAt()).isEqualTo(firstTime);

        send(HttpMethod.PUT, item, ownerToken, "{\"status\": \"WATCHING\"}")
                .andExpect(jsonPath("$.finishedAt").value(nullValue()));
    }

    // The bulk update

    @Test
    void bulkUpdateChangesOnlyThisListAndThisStatus() throws Exception {
        String list = createList("All", false);
        String otherList = createList("Other", false);
        Media planned = mediaRepository.save(new Movie("Planned"));
        Media elsewhere = mediaRepository.save(new Movie("Elsewhere"));
        addItem(list, movie, "WATCHING");
        addItem(list, series, "WATCHING");
        addItem(list, planned, "PLANNED");
        addItem(otherList, elsewhere, "WATCHING");

        send(HttpMethod.PATCH, list + "/items", ownerToken, bulk("WATCHING", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(2));

        send(HttpMethod.GET, list + "/items?status=COMPLETED", ownerToken, null)
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].finishedAt").isNotEmpty())
                .andExpect(jsonPath("$.content[1].finishedAt").isNotEmpty());
        send(HttpMethod.GET, list + "/items?status=PLANNED", ownerToken, null)
                .andExpect(jsonPath("$.totalElements").value(1));
        send(HttpMethod.GET, otherList + "/items?status=WATCHING", ownerToken, null)
                .andExpect(jsonPath("$.totalElements").value(1));

        // Back again: the finish times go away
        send(HttpMethod.PATCH, list + "/items", ownerToken, bulk("COMPLETED", "DROPPED"))
                .andExpect(jsonPath("$.updated").value(2));
        send(HttpMethod.GET, list + "/items?status=DROPPED", ownerToken, null)
                .andExpect(jsonPath("$.content[0].finishedAt").value(nullValue()));
        send(HttpMethod.PATCH, list + "/items", ownerToken, bulk("COMPLETED", "DROPPED"))
                .andExpect(jsonPath("$.updated").value(0));
    }

    @Test
    void bulkUpdateNeedsTwoDifferentStatuses() throws Exception {
        String list = createList("All", false);

        send(HttpMethod.PATCH, list + "/items", ownerToken, bulk("COMPLETED", "COMPLETED"))
                .andExpect(status().isBadRequest());
        send(HttpMethod.PATCH, list + "/items", ownerToken, """
                {"fromStatus": "PLANNED"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.toStatus").exists());
    }

    // What the database deletes by itself

    @Test
    void deletingATitleOrAUserDeletesTheItemsAndLists() throws Exception {
        String list = createList("All", false);
        addItem(list, movie, "PLANNED");
        addItem(list, series, "PLANNED");

        mediaRepository.deleteById(movie.getId());
        assertThat(itemRepository.count()).isEqualTo(1);

        userRepository.deleteById(owner.getId());
        assertThat(itemRepository.count()).isZero();
        assertThat(watchlistRepository.count()).isZero();
        assertThat(mediaRepository.existsById(series.getId())).isTrue();
    }

    /** Creates a list of the owner and gives its address. */
    private String createList(String name, boolean isPublic) throws Exception {
        return send(HttpMethod.POST, "/api/watchlists", ownerToken, """
                {"name": "%s", "isPublic": %s}""".formatted(name, isPublic))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getHeader("Location");
    }

    /** Puts a title in a list of the owner and gives the address of the item. */
    private String addItem(String list, Media media, String status) throws Exception {
        return send(HttpMethod.POST, list + "/items", ownerToken, newItem(media, status))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    private static String newItem(Media media, String status) {
        return """
                {"mediaId": "%s", "status": "%s"}""".formatted(media.getId(), status);
    }

    private static String bulk(String fromStatus, String toStatus) {
        return """
                {"fromStatus": "%s", "toStatus": "%s"}""".formatted(fromStatus, toStatus);
    }

    private ResultActions send(HttpMethod method, String url, String token, String json) throws Exception {
        var builder = request(method, url).header("Authorization", token);
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mockMvc.perform(builder);
    }
}
