package oto.movietracker.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.UserRepository;
import oto.movietracker.security.PasswordTools;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Creates the first admin at startup, from ADMIN_EMAIL and ADMIN_PASSWORD.
 * Registration makes only users, so without this nobody could ever promote anyone.
 */
@Component
public class AdminSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private static final String DISPLAY_NAME = "admin";
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordTools passwordTools;
    private final String email;
    private final String password;

    public AdminSeeder(UserRepository userRepository, PasswordTools passwordTools,
                       @Value("${admin.email}") String email, @Value("${admin.password}") String password) {
        this.userRepository = userRepository;
        this.passwordTools = passwordTools;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            log.warn("There is no admin: set ADMIN_EMAIL and ADMIN_PASSWORD and restart to create one");
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD must have at least 12 characters");
        }
        if (userRepository.existsByEmail(email.toLowerCase(Locale.ROOT))) {
            log.warn("No admin created: the email in ADMIN_EMAIL belongs to another account");
            return;
        }
        // The birth date is required but has no meaning here; the admin can change the profile later
        userRepository.save(new User(email, passwordTools.hash(password), freeDisplayName(), "Admin", "Admin",
                LocalDate.of(2000, 1, 1), Role.ADMIN));
        log.info("First admin created");
    }

    /** "admin", or "admin2", "admin3" and so on if somebody already has that name. */
    private String freeDisplayName() {
        String name = DISPLAY_NAME;
        for (int number = 2; userRepository.existsByDisplayNameIgnoreCase(name); number++) {
            name = DISPLAY_NAME + number;
        }
        return name;
    }
}
