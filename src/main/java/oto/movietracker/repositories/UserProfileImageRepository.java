package oto.movietracker.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.entities.UserProfileImage;

import java.util.Optional;
import java.util.UUID;

public interface UserProfileImageRepository extends JpaRepository<UserProfileImage, UUID> {

    Optional<UserProfileImage> findByUserId(UUID userId);

    /** One statement. A {@code deleteByUserId} without query would first load the image. */
    @Modifying
    @Query("DELETE FROM UserProfileImage i WHERE i.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
