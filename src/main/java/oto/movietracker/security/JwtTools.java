package oto.movietracker.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import oto.movietracker.entities.User;
import oto.movietracker.exceptions.UnauthorizedException;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Creates and checks the tokens that prove who is calling. */
@Component
public class JwtTools {

    public static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

    private final SecretKey key;

    /** {@code hmacShaKeyFor} refuses a secret under 32 bytes, so the application does not start with a weak one. */
    public JwtTools(@Value("${jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String createToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(TOKEN_LIFETIME)))
                // Named here, because JJWT would choose HS512 for a longer secret
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** The parser checks signature and expiry. Returns the id of the user the token belongs to. */
    public UUID verifyToken(String token) {
        try {
            String subject = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token)
                    .getPayload()
                    .getSubject();
            return UUID.fromString(subject);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("The token is invalid or expired, log in again");
        }
    }
}
