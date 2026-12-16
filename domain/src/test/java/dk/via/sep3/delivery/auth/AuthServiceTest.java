package dk.via.sep3.delivery.auth;

import dk.via.sep3.delivery.error.NotAuthenticatedException;
import dk.via.sep3.delivery.support.Fixtures;
import dk.via.sep3.delivery.support.MovableClock;
import dk.via.sep3.delivery.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** F1: login, sessioner og udløb. */
@SpringBootTest
@Import(Fixtures.Config.class)
class AuthServiceTest {

    @Autowired AuthService auth;
    @Autowired Fixtures data;
    @Autowired MovableClock clock;

    @BeforeEach
    void setUp() {
        data.reset();
    }

    @Test
    void loginGivesASessionThatIdentifiesTheUserAndRole() {
        SessionEntity session = auth.login("ali", Fixtures.PASSWORD);

        Actor actor = auth.authenticate(session.getToken());
        assertEquals(data.ali.getId(), actor.userId());
        assertEquals(Role.CHAUFFOER, actor.role());
        assertEquals(Fixtures.AARHUS, actor.warehouseId());
    }

    @Test
    void passwordIsStoredAsHashNotPlainText() {
        assertNotEquals(Fixtures.PASSWORD, data.ali.getPasswordHash());
    }

    @Test
    void wrongPasswordOrUnknownUserIsRejected() {
        assertThrows(NotAuthenticatedException.class, () -> auth.login("ali", "forkert"));
        assertThrows(NotAuthenticatedException.class, () -> auth.login("ingen", Fixtures.PASSWORD));
    }

    @Test
    void missingOrUnknownTokenIsRejected() {
        assertThrows(NotAuthenticatedException.class, () -> auth.authenticate(null));
        assertThrows(NotAuthenticatedException.class, () -> auth.authenticate("findes-ikke"));
    }

    @Test
    void sessionExpiresAfterItsLifetime() {
        String token = auth.login("ali", Fixtures.PASSWORD).getToken();

        clock.advance(AuthService.SESSION_LIFETIME.minus(Duration.ofMinutes(1)));
        auth.authenticate(token);

        clock.advance(Duration.ofMinutes(1));
        NotAuthenticatedException e = assertThrows(NotAuthenticatedException.class, () -> auth.authenticate(token));
        assertEquals("Sessionen er udløbet. Log ind igen", e.getMessage());
    }

    @Test
    void logoutDeletesTheSession() {
        String token = auth.login("ali", Fixtures.PASSWORD).getToken();
        auth.logout(token);
        assertThrows(NotAuthenticatedException.class, () -> auth.authenticate(token));
    }
}
