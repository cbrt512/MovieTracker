package oto.movietracker.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.BadRequestException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The application itself made an admin when it started; each test begins without it. */
class AdminSeederTest extends AbstractIntegrationTest {

    /** The values of application-test.properties. */
    private static final String EMAIL = "admin@example.com";
    private static final String ADMIN_PASSWORD = "dummy-admin-password";

    @Autowired
    private AdminSeeder adminSeeder;

    @BeforeEach
    void deleteAdmin() {
        userRepository.findByEmail(EMAIL).ifPresent(userRepository::delete);
    }

    @AfterEach
    void restoreAdmin() {
        deleteAdmin();
        adminSeeder.run();
    }

    @Test
    void createsAnAdminWhoCanLogIn() throws Exception {
        adminSeeder.run();

        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
        login(EMAIL, ADMIN_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void doesNothingIfAnAdminExists() {
        createUser(Role.ADMIN);

        adminSeeder.run();

        assertThat(userRepository.existsByEmail(EMAIL)).isFalse();
    }

    @Test
    void blankValuesCreateNobody() {
        seederWith(EMAIL, "").run();
        seederWith("", ADMIN_PASSWORD).run();

        assertThat(userRepository.existsByRole(Role.ADMIN)).isFalse();
    }

    @Test
    void shortPasswordStopsTheStart() {
        assertThatThrownBy(() -> seederWith(EMAIL, "too-short").run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("too-short");
    }

    /** 40 characters, but 80 bytes: more than BCrypt can read. */
    @Test
    void passwordOverTheBytesOfBcryptStopsTheStart() {
        assertThatThrownBy(() -> seederWith(EMAIL, "è".repeat(40)).run())
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("72 bytes");
        assertThat(userRepository.existsByRole(Role.ADMIN)).isFalse();
    }

    @Test
    void takenDisplayNamesGiveTheAdminTheNextFreeOne() {
        for (String takenName : new String[]{"Admin", "admin2"}) {
            User user = createUser(Role.USER);
            user.setDisplayName(takenName);
            userRepository.save(user);
        }

        adminSeeder.run();

        User admin = userRepository.findByEmail(EMAIL).orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getDisplayName()).isEqualTo("admin3");
    }

    @Test
    void neverChangesAnExistingAccount() {
        User user = createUser(Role.USER);

        seederWith(user.getEmail(), ADMIN_PASSWORD).run();

        User found = userRepository.findById(user.getId()).orElseThrow();
        assertThat(found.getRole()).isEqualTo(Role.USER);
        assertThat(found.getPassword()).isEqualTo(user.getPassword());
    }

    private AdminSeeder seederWith(String email, String password) {
        return new AdminSeeder(userRepository, passwordTools, email, password);
    }
}
