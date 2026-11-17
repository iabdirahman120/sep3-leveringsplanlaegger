package dk.via.sep3.delivery.auth;

import dk.via.sep3.delivery.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * En session er en række i tabellen, ikke et JWT. Slettes rækken, er
 * sessionen væk ved næste kald. Det er hele pointen med beslutningen.
 */
@Entity
@Table(name = "sessions")
public class SessionEntity {

    // 256 tilfældige bit. Kan ikke gættes, og det er det, browserens cookie bærer.
    @Id
    private String token;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private UserAccount user;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    protected SessionEntity() {
    }

    public SessionEntity(String token, UserAccount user, Instant createdAt, Instant expiresAt) {
        this.token = token;
        this.user = user;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public String getToken() {
        return token;
    }

    public UserAccount getUser() {
        return user;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
