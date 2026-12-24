package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;

import oto.movietracker.entities.enums.Role;

/** An unknown role does not even become a {@code Role}: the JSON is refused with 400. */
public record RoleRequest(
        @NotNull Role role
) {
}
