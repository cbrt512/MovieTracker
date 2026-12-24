package oto.movietracker.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admins' user list: filters, sort and pages. Three users share a surname that nobody else has. */
class UserSearchTest extends AbstractIntegrationTest {

    private String surname;
    private String token;
    private User ada;
    private User bob;
    private User eva;

    @BeforeEach
    void createThreeUsers() throws Exception {
        surname = "Rare" + UUID.randomUUID().toString().substring(0, 8);
        token = bearer(createUser(Role.ADMIN));
        ada = createNamedUser("Ada", Role.USER, true);
        bob = createNamedUser("Bob", Role.MODERATOR, true);
        eva = createNamedUser("E_a", Role.USER, false);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"USER", "MODERATOR"})
    void onlyAdminsSeeOtherUsers(Role role) throws Exception {
        String notAdmin = bearer(createUser(role));

        call(notAdmin, "/api/users").andExpect(status().isForbidden());
        call(notAdmin, "/api/users/" + ada.getId()).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/" + ada.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    void adminReadsOneUser() throws Exception {
        call(token, "/api/users/" + ada.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ada.getEmail()))
                .andExpect(jsonPath("$.birthDate").value("1990-01-01"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        call(token, "/api/users/" + UUID.randomUUID()).andExpect(status().isNotFound());
        call(token, "/api/users/not-an-id").andExpect(status().isBadRequest());
    }

    @Test
    void textFindsEmailDisplayNameNameAndSurname() throws Exception {
        assertThat(find("search=" + surname.toUpperCase())).containsExactlyInAnyOrder(id(ada), id(bob), id(eva));
        assertThat(find("search=bob " + surname)).containsExactly(id(bob));
        assertThat(find("search=" + ada.getEmail())).containsExactly(id(ada));
        assertThat(find("search=" + ada.getDisplayName())).containsExactly(id(ada));
    }

    @Test
    void percentAndUnderscoreAreNormalCharacters() throws Exception {
        assertThat(find("search=_a " + surname)).containsExactly(id(eva));
        assertThat(find("search=%" + surname)).isEmpty();
        assertThat(find("search=!" + surname)).isEmpty();
    }

    /** The database may hold other users, so these tests look only at what is in the list and what is not. */
    @Test
    void eachFilterWorksAlone() throws Exception {
        assertThat(find("role=USER")).contains(id(ada), id(eva)).doesNotContain(id(bob));
        assertThat(find("active=true")).contains(id(ada), id(bob)).doesNotContain(id(eva));
        assertThat(find("active=false")).contains(id(eva)).doesNotContain(id(ada), id(bob));
        assertThat(find("")).contains(id(ada), id(bob), id(eva));
    }

    @Test
    void filtersWorkTogether() throws Exception {
        assertThat(find("role=USER&active=true&search=" + surname)).containsExactly(id(ada));
        assertThat(find("role=MODERATOR&active=false&search=" + surname)).isEmpty();
    }

    @Test
    void pagesAreSortedAndHaveNoPassword() throws Exception {
        assertThat(find("sort=registeredAt,desc&search=" + surname)).containsExactly(id(eva), id(bob), id(ada));
        assertThat(find("sort=surname&sort=registeredAt,asc&search=" + surname))
                .containsExactly(id(ada), id(bob), id(eva));

        call(token, "/api/users?page=1&size=2&sort=registeredAt&search=" + surname)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id(eva)))
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.pageNumber").value(1))
                .andExpect(jsonPath("$.pageSize").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.hasPrevious").value(true));
    }

    @Test
    void pageSizeIsCappedAndSortExtrasAreIgnored() throws Exception {
        call(token, "/api/users?size=1000").andExpect(status().isOk()).andExpect(jsonPath("$.pageSize").value(50));
        call(token, "/api/users?sort=registeredAt,asc,ignorecase").andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"sort=passwordHash", "sort=nothing", "role=KING", "active=maybe", "page=2147483647"})
    void badParametersGive400(String query) throws Exception {
        call(token, "/api/users?" + query).andExpect(status().isBadRequest());
    }

    /** The character NUL cannot be stored in PostgreSQL, not even as a parameter. */
    @Test
    void textWithNulGives400() throws Exception {
        mockMvc.perform(get("/api/users").param("search", "a\0b").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
    }

    private User createNamedUser(String name, Role role, boolean active) {
        User user = createUser(role);
        user.setName(name);
        user.setSurname(surname);
        user.setActive(active);
        return userRepository.save(user);
    }

    private ResultActions call(String bearer, String url) throws Exception {
        return mockMvc.perform(get(url.replace("%", "%25")).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    /** The ids on the first page, in order. */
    private List<String> find(String query) throws Exception {
        String answer = call(token, "/api/users?size=50&" + query)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.content[*].id");
    }

    private String id(User user) {
        return user.getId().toString();
    }
}
