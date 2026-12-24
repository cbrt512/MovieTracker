package oto.movietracker.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.Role;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Emails are stored in lower case, so the callers must pass them in lower case. */
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByDisplayNameIgnoreCase(String displayName);

    boolean existsByRole(Role role);

    /** Locks the rows found until the transaction ends ({@code select ... for update}). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<User> findByRoleAndActiveTrue(Role role);

    /**
     * The admins' user list. A filter that is null is off; the pattern is never null, see {@link LikePattern}.
     * The casts are needed because PostgreSQL cannot guess the type of a null parameter.
     */
    @Query("""
            SELECT u FROM User u
            WHERE (CAST(:role AS string) IS NULL OR u.role = :role)
              AND (CAST(:active AS boolean) IS NULL OR u.active = :active)
              AND (LOWER(u.email) LIKE LOWER(:pattern) ESCAPE '!'
                   OR LOWER(u.displayName) LIKE LOWER(:pattern) ESCAPE '!'
                   OR LOWER(CONCAT(u.name, ' ', u.surname)) LIKE LOWER(:pattern) ESCAPE '!')
            """)
    Page<User> search(@Param("role") Role role, @Param("active") Boolean active, @Param("pattern") String pattern,
                      Pageable pageable);
}
