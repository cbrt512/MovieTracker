package oto.movietracker.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.UnauthorizedException;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** No Spring context. The 64-byte secret has the length that {@code openssl rand -base64 48} gives. */
class JwtToolsTest {

    private static final String SECRET = "dummy-secret-".repeat(5).substring(0, 64);

    private final SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    private final JwtTools jwtTools = new JwtTools(SECRET);
    private final User user = new User("ada@example.com", "no-hash", "ada", "Ada", "Test",
            LocalDate.of(1990, 1, 1), Role.MODERATOR);

    @BeforeEach
    void giveTheUserAnId() {
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
    }

    @Test
    void tokenHoldsIdRoleAndOneHourOfLife() {
        Jws<Claims> token = Jwts.parser().verifyWith(key).build().parseSignedClaims(jwtTools.createToken(user));
        Claims claims = token.getPayload();

        assertThat(token.getHeader().getAlgorithm()).isEqualTo("HS256");
        assertThat(claims.keySet()).containsExactlyInAnyOrder("sub", "role", "iat", "exp");
        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.get("role")).isEqualTo("MODERATOR");
        assertThat(Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()))
                .isEqualTo(Duration.ofHours(1));
    }

    @Test
    void goodTokenGivesTheUserId() {
        assertThat(jwtTools.verifyToken(jwtTools.createToken(user))).isEqualTo(user.getId());
    }

    @Test
    void badTokensAreRefused() {
        String subject = user.getId().toString();
        String expired = Jwts.builder().subject(subject)
                .expiration(Date.from(Instant.now().minusSeconds(60))).signWith(key).compact();
        String unsigned = Jwts.builder().subject(subject).compact();
        String otherKey = new JwtTools("another-secret-".repeat(3)).createToken(user);
        String notAnId = Jwts.builder().subject("ada").signWith(key).compact();

        for (String token : new String[]{expired, unsigned, otherKey, notAnId, "nonsense", ""}) {
            assertThatThrownBy(() -> jwtTools.verifyToken(token)).isInstanceOf(UnauthorizedException.class);
        }
    }

    @Test
    void missingOrShortSecretStopsTheStart() {
        assertThatThrownBy(() -> new JwtTools("")).isInstanceOf(WeakKeyException.class);
        assertThatThrownBy(() -> new JwtTools("x".repeat(31))).isInstanceOf(WeakKeyException.class);
    }
}
