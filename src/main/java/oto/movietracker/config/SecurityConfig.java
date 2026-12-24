package oto.movietracker.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import oto.movietracker.repositories.UserRepository;
import oto.movietracker.security.JwtFilter;
import oto.movietracker.security.JwtTools;
import oto.movietracker.security.SecurityErrorHandler;

/** Who may call what. Roles are checked on the methods, with {@code @PreAuthorize}. */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, JwtTools jwtTools, UserRepository userRepository, SecurityErrorHandler errorHandler,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        // The token travels in a header, not in a cookie: no session, and CSRF has nothing to abuse
        http.csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        // Uses the CorsConfigurationSource bean of CorsConfig
        http.cors(Customizer.withDefaults());

        // Only the public routes are listed: a route we forget is closed to guests, but open to every logged-in user.
        // So each method for moderators or admins needs its own @PreAuthorize.
        // A new GET under /api/media or /api/genres is public at once.
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers("/api/auth/**", "/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/media/**", "/api/genres/**").permitAll()
                .anyRequest().authenticated());

        http.addFilterBefore(new JwtFilter(jwtTools, userRepository, exceptionResolver),
                UsernamePasswordAuthenticationFilter.class);
        http.exceptionHandling(errors -> errors
                .authenticationEntryPoint(errorHandler)
                .accessDeniedHandler(errorHandler));
        return http.build();
    }

    /** BCrypt adds a salt to each hash; strength 12 makes guessing slow. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
