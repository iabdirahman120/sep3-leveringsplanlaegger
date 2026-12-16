package dk.via.sep3.delivery.auth;

import dk.via.sep3.delivery.error.NotAuthenticatedException;
import dk.via.sep3.delivery.user.UserAccount;
import dk.via.sep3.delivery.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

@Service
public class AuthService {

    /** En arbejdsdag. Derefter skal man logge ind igen. */
    public static final Duration SESSION_LIFETIME = Duration.ofHours(8);

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepository users, SessionRepository sessions, PasswordEncoder passwords, Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.passwords = passwords;
        this.clock = clock;
    }

    /** Tjekker brugernavn og adgangskode og opretter en ny række i sessions. */
    @Transactional
    public SessionEntity login(String username, String password) {
        UserAccount user = users.findByUsername(username).orElse(null);
        // Samme besked uanset hvad der var galt, så man ikke kan gætte brugernavne.
        if (user == null || !user.isActive() || !passwords.matches(password, user.getPasswordHash())) {
            throw new NotAuthenticatedException("Forkert brugernavn eller adgangskode");
        }
        Instant now = clock.instant();
        return sessions.save(new SessionEntity(newToken(), user, now, now.plus(SESSION_LIFETIME)));
    }

    /**
     * Kaldes på hvert eneste gRPC-kald af AuthInterceptor. Ét databaseopslag
     * pr. kald er prisen for, at en deaktivering virker med det samme.
     */
    @Transactional(readOnly = true)
    public Actor authenticate(String token) {
        if (token == null || token.isBlank()) {
            throw new NotAuthenticatedException("Ikke logget ind");
        }
        SessionEntity session = sessions.findById(token)
                .orElseThrow(() -> new NotAuthenticatedException("Sessionen findes ikke. Log ind igen"));
        if (session.isExpired(clock.instant())) {
            throw new NotAuthenticatedException("Sessionen er udløbet. Log ind igen");
        }
        if (!session.getUser().isActive()) {
            throw new NotAuthenticatedException("Brugeren er deaktiveret");
        }
        return Actor.of(session.getUser());
    }

    @Transactional
    public void logout(String token) {
        sessions.deleteById(token);
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
