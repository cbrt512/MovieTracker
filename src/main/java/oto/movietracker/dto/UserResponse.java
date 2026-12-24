package oto.movietracker.dto;

import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An account as its owner and the admins see it: everything except the password hash.
 * {@code imageUrl} is always filled: a user without an own image has the default image there.
 */
public record UserResponse(
        UUID id,
        String email,
        String displayName,
        String name,
        String surname,
        LocalDate birthDate,
        String country,
        String bio,
        Role role,
        boolean active,
        Instant registeredAt,
        String imageUrl
) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getName(),
                user.getSurname(), user.getBirthDate(), user.getCountry(), user.getBio(), user.getRole(),
                user.isActive(), user.getRegisteredAt(),
                ImageResponse.urlOf(user.getId()));
    }
}
