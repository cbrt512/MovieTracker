package oto.movietracker.dto;

/** The client sends the token back in the header {@code Authorization: Bearer <accessToken>}. */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds
) {
}
