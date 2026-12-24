package oto.movietracker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** The excluded class would create a default user with a generated password; our users are in the database. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class MovieTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MovieTrackerApplication.class, args);
    }
}
