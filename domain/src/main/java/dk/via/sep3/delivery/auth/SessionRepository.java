package dk.via.sep3.delivery.auth;

import dk.via.sep3.delivery.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SessionRepository extends JpaRepository<SessionEntity, String> {

    /** Én DELETE-sætning, der fjerner alle brugerens sessioner. Returnerer antallet. */
    @Modifying
    @Query("delete from SessionEntity s where s.user = :user")
    int deleteAllForUser(@Param("user") UserAccount user);
}
