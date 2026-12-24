package oto.movietracker.services;

import org.springframework.stereotype.Service;

import oto.movietracker.dto.LoginRequest;
import oto.movietracker.dto.LoginResponse;
import oto.movietracker.dto.RegisterRequest;
import oto.movietracker.dto.UserResponse;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.ForbiddenException;
import oto.movietracker.exceptions.UnauthorizedException;
import oto.movietracker.repositories.UserRepository;
import oto.movietracker.security.JwtTools;
import oto.movietracker.security.PasswordTools;

import java.util.Locale;

/** Registration and login. */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordTools passwordTools;
    private final JwtTools jwtTools;

    public AuthService(UserRepository userRepository, PasswordTools passwordTools, JwtTools jwtTools) {
        this.userRepository = userRepository;
        this.passwordTools = passwordTools;
        this.jwtTools = jwtTools;
    }

    /**
     * Every new account is a USER. If two equal requests arrive at once, both can pass the checks;
     * then a unique constraint or index of the database stops the second one, which also gives 409.
     */
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email().toLowerCase(Locale.ROOT))) {
            throw new ConflictException("This email is already registered");
        }
        if (userRepository.existsByDisplayNameIgnoreCase(request.displayName())) {
            throw new ConflictException("This display name is already taken");
        }
        User user = new User(request.email(), passwordTools.hash(request.password()), request.displayName(),
                request.name(), request.surname(), request.birthDate(), Role.USER);
        user.setCountry(request.country());
        user.setBio(request.bio());
        return UserResponse.from(userRepository.save(user));
    }

    public LoginResponse login(LoginRequest request) {
        // Same answer for an unknown email and a wrong password, so a stranger does not learn which one it was
        User user = userRepository.findByEmail(request.email().toLowerCase(Locale.ROOT))
                .filter(found -> passwordTools.matches(request.password(), found))
                .orElseThrow(() -> new UnauthorizedException("Wrong email or password"));
        // Checked last: only who knows the password learns that the account is disabled
        if (!user.isActive()) {
            throw new ForbiddenException("This account is disabled");
        }
        return new LoginResponse(jwtTools.createToken(user), "Bearer", JwtTools.TOKEN_LIFETIME.toSeconds());
    }
}
