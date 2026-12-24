package oto.movietracker.services;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.dto.DeleteAccountRequest;
import oto.movietracker.dto.ProfileRequest;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.ConflictException;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The rule of the last active admin, and changes to accounts at the same moment. */
class UserServiceTest extends AbstractIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private TransactionTemplate transaction;

    private User admin;

    /** If the seeder's admin is in the database he would count too, so he is disabled during these tests. */
    @BeforeEach
    void leaveOneActiveAdmin() {
        setSeededAdminActive(false);
        admin = createUser(Role.ADMIN);
    }

    @AfterEach
    void enableSeededAdmin() {
        setSeededAdminActive(true);
    }

    @Test
    void lastAdminCannotBeDemotedDisabledOrDeleted() {
        assertThatThrownBy(() -> userService.changeRole(admin.getId(), Role.USER))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> userService.changeStatus(admin.getId(), false))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> userService.deleteAccount(admin.getId(), new DeleteAccountRequest(PASSWORD)))
                .isInstanceOf(ConflictException.class);

        assertThat(activeAdmins()).isEqualTo(1);
    }

    @Test
    void changesThatKeepTheLastAdminAreAllowed() {
        User user = createUser(Role.MODERATOR);

        userService.changeRole(admin.getId(), Role.ADMIN);
        userService.changeStatus(admin.getId(), true);
        userService.changeRole(user.getId(), Role.USER);
        userService.changeStatus(user.getId(), false);

        assertThat(activeAdmins()).isEqualTo(1);
    }

    @Test
    void withASecondAdminTheFirstCanBeDemoted() {
        createUser(Role.ADMIN);

        assertThat(userService.changeRole(admin.getId(), Role.USER).role()).isEqualTo(Role.USER);
        assertThat(activeAdmins()).isEqualTo(1);
    }

    @Test
    void withASecondAdminTheFirstCanBeDeleted() {
        createUser(Role.ADMIN);

        userService.deleteAccount(admin.getId(), new DeleteAccountRequest(PASSWORD));

        assertThat(userRepository.existsById(admin.getId())).isFalse();
        assertThat(activeAdmins()).isEqualTo(1);
    }

    @Test
    void twoAdminsDemotedAtTheSameMomentLeaveOne() throws Exception {
        User other = createUser(Role.ADMIN);
        CyclicBarrier start = new CyclicBarrier(2);

        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> results = threads.invokeAll(List.of(demote(admin, start), demote(other, start)));

            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(activeAdmins()).isEqualTo(1);
    }

    @Test
    void aRoleChangeDoesNotUndoABanMadeMeanwhile() {
        User user = createUser(Role.USER);

        transaction.executeWithoutResult(status -> {
            userService.changeRole(user.getId(), Role.ADMIN);
            inAnotherTransaction(() -> userService.changeStatus(user.getId(), false));
        });

        User found = userRepository.findById(user.getId()).orElseThrow();
        assertThat(found.getRole()).isEqualTo(Role.ADMIN);
        assertThat(found.isActive()).isFalse();
    }

    @Test
    void aStatusChangeDoesNotUndoADemotionMadeMeanwhile() {
        User user = createUser(Role.MODERATOR);
        userService.changeStatus(user.getId(), false);

        transaction.executeWithoutResult(status -> {
            userService.changeStatus(user.getId(), true);
            inAnotherTransaction(() -> userService.changeRole(user.getId(), Role.USER));
        });

        User found = userRepository.findById(user.getId()).orElseThrow();
        assertThat(found.getRole()).isEqualTo(Role.USER);
        assertThat(found.isActive()).isTrue();
    }

    @Test
    void aProfileEditDoesNotUndoADemotionAndABanMadeMeanwhile() {
        User user = createUser(Role.MODERATOR);
        ProfileRequest request = new ProfileRequest(user.getEmail(), user.getDisplayName(), "Grace", "Hopper",
                user.getBirthDate(), null, null, null);

        transaction.executeWithoutResult(status -> {
            userService.updateProfile(user.getId(), request);
            inAnotherTransaction(() -> userService.changeRole(user.getId(), Role.USER));
            inAnotherTransaction(() -> userService.changeStatus(user.getId(), false));
        });

        User found = userRepository.findById(user.getId()).orElseThrow();
        assertThat(found.getName()).isEqualTo("Grace");
        assertThat(found.getRole()).isEqualTo(Role.USER);
        assertThat(found.isActive()).isFalse();
    }

    /** The exception handler makes it a 409. A promotion takes no lock, so the deletion does not have to wait. */
    @Test
    void anAccountDeletedMeanwhileIsNoticed() {
        User user = createUser(Role.USER);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            userService.changeRole(user.getId(), Role.ADMIN);
            inAnotherTransaction(() -> userService.deleteAccount(user.getId(), new DeleteAccountRequest(PASSWORD)));
        })).isInstanceOf(OptimisticLockingFailureException.class);
    }

    /** Another thread has its own transaction, which is committed when this method returns. */
    private void inAnotherTransaction(Runnable change) {
        CompletableFuture.runAsync(change).join();
    }

    /** True if the demotion worked, false if it was refused. */
    private Callable<Boolean> demote(User user, CyclicBarrier start) {
        return () -> {
            start.await();
            try {
                userService.changeRole(user.getId(), Role.USER);
                return true;
            } catch (ConflictException ex) {
                return false;
            }
        };
    }

    private long activeAdmins() {
        return userRepository.findAll().stream()
                .filter(user -> user.getRole() == Role.ADMIN && user.isActive())
                .count();
    }

    private void setSeededAdminActive(boolean active) {
        userRepository.findByEmail("admin@example.com").ifPresent(seeded -> {
            seeded.setActive(active);
            userRepository.save(seeded);
        });
    }
}
