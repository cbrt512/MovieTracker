package oto.movietracker.dto;

import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import java.time.Instant;
import java.util.UUID;

/** One line of the admins' user list. */
public record UserSummary(
        UUID id,
        String email,
        String displayName,
        String name,
        String surname,
        Role role,
        boolean active,
        Instant registeredAt
) {

    public static UserSummary from(User user) {
        return new UserSummary(user.getId(), user.getEmail(), user.getDisplayName(), user.getName(),
                user.getSurname(), user.getRole(), user.isActive(), user.getRegisteredAt());
    }
}
