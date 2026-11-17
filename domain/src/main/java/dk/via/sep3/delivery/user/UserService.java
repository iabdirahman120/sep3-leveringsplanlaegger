package dk.via.sep3.delivery.user;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.auth.SessionRepository;
import dk.via.sep3.delivery.error.NotFoundException;
import dk.via.sep3.delivery.order.OrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository users;
    private final SessionRepository sessions;
    private final OrderService orders;

    public UserService(UserRepository users, SessionRepository sessions, OrderService orders) {
        this.users = users;
        this.sessions = sessions;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public List<UserAccount> listDrivers(Actor actor) {
        actor.requireDisponent();
        return users.findAllByRoleOrderByWarehouseIdAscDisplayNameAsc(Role.CHAUFFOER);
    }

    public record Deactivation(int sessionsDeleted, List<UUID> releasedOrderIds) {
    }

    /**
     * F10 og I5 i én transaktion: deaktivér, slet sessioner, frigiv ordrer.
     * Fordi sessionen er en række i databasen, er chaufføren afvist ved sit
     * næste kald. Med et JWT ville han være logget ind, til tokenet udløb.
     */
    @Transactional
    public Deactivation deactivateDriver(Actor actor, UUID driverId) {
        actor.requireDisponent();
        UserAccount driver = users.findById(driverId)
                .filter(u -> u.getRole() == Role.CHAUFFOER)
                .orElseThrow(() -> new NotFoundException("Chaufføren findes ikke"));
        driver.deactivate();
        int deleted = sessions.deleteAllForUser(driver);
        List<UUID> released = orders.releaseOrdersOf(actor, driver);
        return new Deactivation(deleted, released);
    }
}
