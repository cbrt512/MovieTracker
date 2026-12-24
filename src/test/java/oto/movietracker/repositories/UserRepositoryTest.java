package oto.movietracker.repositories;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserRepositoryTest extends AbstractIntegrationTest {

    @Test
    void savedUserCanBeReadBack() {
        User saved = createUser(Role.MODERATOR);

        User found = userRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getEmail()).isEqualTo(saved.getEmail());
        assertThat(found.getRole()).isEqualTo(Role.MODERATOR);
        assertThat(found.isActive()).isTrue();
        assertThat(found.getRegisteredAt()).isNotNull();
    }

    @Test
    void databaseRefusesTheSameEmailInOtherCase() {
        User first = createUser(Role.USER);
        User second = new User(first.getEmail().toUpperCase(), "no-hash", "another name", "Ada", "Test",
                LocalDate.of(1990, 1, 1), Role.USER);

        assertThatThrownBy(() -> userRepository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRefusesTheSameDisplayNameInOtherCase() {
        User first = createUser(Role.USER);
        User second = new User("other-" + first.getEmail(), "no-hash", first.getDisplayName().toUpperCase(), "Ada",
                "Test", LocalDate.of(1990, 1, 1), Role.USER);

        assertThatThrownBy(() -> userRepository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
