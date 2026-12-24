package oto.movietracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import oto.movietracker.entities.User;
import oto.movietracker.exceptions.UnauthorizedException;
import oto.movietracker.repositories.UserRepository;

import java.io.IOException;

/**
 * Reads the token of each request and tells Spring Security who is calling.
 * Not a {@code @Component}: Spring Boot would then also run it outside the security chain.
 */
public class JwtFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";
    private static final RequestMatcher AUTH_ROUTES =
            PathPatternRequestMatcher.withDefaults().matcher("/api/auth/**");

    private final JwtTools jwtTools;
    private final UserRepository userRepository;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtFilter(JwtTools jwtTools, UserRepository userRepository, HandlerExceptionResolver exceptionResolver) {
        this.jwtTools = jwtTools;
        this.userRepository = userRepository;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        // No header: a guest. SecurityConfig decides which routes are open to guests.
        if (header != null) {
            try {
                logIn(findUser(header));
            } catch (RuntimeException ex) {
                // A filter runs before the controllers, so the global handler needs a direct call
                exceptionResolver.resolveException(request, response, null, ex);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /** Register and login ignore the header, so an old token does not stop a new login. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return AUTH_ROUTES.matches(request);
    }

    /** Role and status come from the database, not from the token: a ban or a demotion works at once. */
    private User findUser(String header) {
        if (!header.startsWith(PREFIX)) {
            throw new UnauthorizedException("The Authorization header must be: Bearer <token>");
        }
        return userRepository.findById(jwtTools.verifyToken(header.substring(PREFIX.length())))
                .filter(User::isEnabled)
                .orElseThrow(() -> new UnauthorizedException("This account does not exist or is disabled"));
    }

    private void logIn(User user) {
        Authentication authentication =
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }
}
