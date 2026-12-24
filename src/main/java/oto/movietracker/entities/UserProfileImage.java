package oto.movietracker.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

/**
 * The profile image of a user. It has its own table, so that loading a user never loads the bytes.
 * {@code User} has no field back: Hibernate would load the image with every user, even a lazy one.
 */
@Entity
@Table(name = "user_profile_images")
public class UserProfileImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** When the user is deleted, the database deletes the image too. */
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, length = 20)
    private String contentType;

    @Column(nullable = false)
    private int sizeBytes;

    /** PostgreSQL type {@code bytea}. With {@code @Lob} it would be a large object, outside this table. */
    @Column(nullable = false)
    private byte[] data;

    @Column(nullable = false)
    private Instant updatedAt;

    protected UserProfileImage() {
        // for JPA
    }

    public UserProfileImage(User user) {
        this.user = user;
    }

    /** Type, size and time always change together with the bytes. */
    public void replace(String contentType, byte[] data) {
        this.contentType = contentType;
        this.data = data;
        this.sizeBytes = data.length;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getContentType() {
        return contentType;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public byte[] getData() {
        return data;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
