package oto.movietracker.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import oto.movietracker.entities.User;
import oto.movietracker.exceptions.BadRequestException;

import java.nio.charset.StandardCharsets;

/** Hashes and checks passwords. Only the hash is ever stored. */
@Component
public class PasswordTools {

    /** BCrypt reads no more than this. */
    private static final int MAX_BYTES = 72;

    private final PasswordEncoder passwordEncoder;

    public PasswordTools(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    /** {@code @Size} counts characters, but an accented letter or an emoji takes 2 to 4 bytes. */
    public String hash(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new BadRequestException(
                    "The password is too long: at most 72 bytes (accented letters and emoji take more than one)");
        }
        return passwordEncoder.encode(password);
    }

    /** BCrypt reads the salt from the stored hash, so a hash can be checked but not turned back. */
    public boolean matches(String password, User user) {
        return passwordEncoder.matches(password, user.getPassword());
    }
}
