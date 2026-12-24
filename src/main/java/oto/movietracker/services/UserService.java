package oto.movietracker.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.DeleteAccountRequest;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.PasswordRequest;
import oto.movietracker.dto.ProfileRequest;
import oto.movietracker.dto.UserResponse;
import oto.movietracker.dto.UserSummary;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.BadRequestException;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.repositories.LikePattern;
import oto.movietracker.repositories.UserRepository;
import oto.movietracker.security.PasswordTools;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Changes to existing accounts. */
@Service
public class UserService {

    private static final List<String> SORT_FIELDS = List.of("registeredAt", "surname", "email");

    private final UserRepository userRepository;
    private final PasswordTools passwordTools;

    public UserService(UserRepository userRepository, PasswordTools passwordTools) {
        this.userRepository = userRepository;
        this.passwordTools = passwordTools;
    }

    // The own account. The user is loaded again by id: the one in the token filter belongs to no transaction,
    // and saving it would also write back its old role and status

    /**
     * No {@code save}: Hibernate writes the changes of a loaded entity when the transaction ends.
     * The login token holds the id and not the email, so it stays valid.
     * A new email needs the current password: otherwise someone at an open session could take over the login.
     */
    @Transactional
    public UserResponse updateProfile(UUID id, ProfileRequest request) {
        User user = findUser(id);
        String email = request.email().toLowerCase(Locale.ROOT);
        if (!email.equals(user.getEmail())) {
            if (request.currentPassword() == null) {
                throw new BadRequestException("A new email needs the current password");
            }
            checkPassword(request.currentPassword(), user);
            if (userRepository.existsByEmail(email)) {
                throw new ConflictException("This email is already registered");
            }
        }
        // A change of upper and lower case only would find the user himself
        if (!request.displayName().equalsIgnoreCase(user.getDisplayName())
                && userRepository.existsByDisplayNameIgnoreCase(request.displayName())) {
            throw new ConflictException("This display name is already taken");
        }
        user.setEmail(email);
        user.setDisplayName(request.displayName());
        user.setName(request.name());
        user.setSurname(request.surname());
        user.setBirthDate(request.birthDate());
        user.setCountry(request.country());
        user.setBio(request.bio());
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(UUID id, PasswordRequest request) {
        User user = findUser(id);
        checkPassword(request.currentPassword(), user);
        user.setPasswordHash(passwordTools.hash(request.newPassword()));
    }

    @Transactional
    public void deleteAccount(UUID id, DeleteAccountRequest request) {
        User user = findUser(id);
        checkPassword(request.currentPassword(), user);
        checkNotLastAdmin(user);
        userRepository.delete(user);
    }

    // The accounts of others, for admins

    public PageResponse<UserSummary> search(Role role, Boolean active, String text, Pageable pageable) {
        Page<User> users = userRepository.search(role, active, LikePattern.contains(text),
                SortValidator.check(pageable, SORT_FIELDS));
        return PageResponse.from(users.map(UserSummary::from));
    }

    /** Also used for the own account. */
    public UserResponse getUser(UUID id) {
        return UserResponse.from(findUser(id));
    }

    @Transactional
    public UserResponse changeRole(UUID id, Role role) {
        User user = findUser(id);
        if (role != Role.ADMIN) {
            checkNotLastAdmin(user);
        }
        user.setRole(role);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse changeStatus(UUID id, boolean active) {
        User user = findUser(id);
        if (!active) {
            checkNotLastAdmin(user);
        }
        user.setActive(active);
        return UserResponse.from(user);
    }

    private User findUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("There is no user with id " + id));
    }

    /** 400 and not 401 for a wrong current password: the token is good, only the request is not. */
    private void checkPassword(String currentPassword, User user) {
        if (!passwordTools.matches(currentPassword, user)) {
            throw new BadRequestException("The current password is wrong");
        }
    }

    /**
     * Without an active admin nobody could manage the application any more. The query locks the admins:
     * if two admins demote each other at once, the second request waits and then sees only one left.
     */
    private void checkNotLastAdmin(User user) {
        List<User> activeAdmins = userRepository.findByRoleAndActiveTrue(Role.ADMIN);
        if (activeAdmins.size() == 1 && activeAdmins.getFirst().getId().equals(user.getId())) {
            throw new ConflictException("This is the last active admin: make another admin first");
        }
    }
}
