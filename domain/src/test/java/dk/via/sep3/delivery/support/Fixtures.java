package dk.via.sep3.delivery.support;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.auth.SessionRepository;
import dk.via.sep3.delivery.order.DeliveryOrder;
import dk.via.sep3.delivery.order.NewOrder;
import dk.via.sep3.delivery.order.OrderEventRepository;
import dk.via.sep3.delivery.order.OrderRepository;
import dk.via.sep3.delivery.order.OrderService;
import dk.via.sep3.delivery.stock.StockItem;
import dk.via.sep3.delivery.stock.StockRepository;
import dk.via.sep3.delivery.user.Role;
import dk.via.sep3.delivery.user.UserAccount;
import dk.via.sep3.delivery.user.UserRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Fælles testdata: en disponent, to chauffører i Aarhus, én i Vejle og et
 * lager. Hver test starter med at kalde reset(), så testene ikke påvirker
 * hinanden.
 */
public class Fixtures {

    public static final String AARHUS = "lager-aarhus";
    public static final String VEJLE = "lager-vejle";
    public static final String PASSWORD = "hemmelig";

    private final UserRepository users;
    private final SessionRepository sessions;
    private final OrderRepository orders;
    private final OrderEventRepository events;
    private final StockRepository stock;
    private final OrderService orderService;
    private final PasswordEncoder passwords;

    public UserAccount disponent;
    public UserAccount ali;
    public UserAccount jonas;
    public UserAccount omar;

    public Fixtures(UserRepository users, SessionRepository sessions, OrderRepository orders,
                    OrderEventRepository events, StockRepository stock, OrderService orderService,
                    PasswordEncoder passwords) {
        this.users = users;
        this.sessions = sessions;
        this.orders = orders;
        this.events = events;
        this.stock = stock;
        this.orderService = orderService;
        this.passwords = passwords;
    }

    public void reset() {
        events.deleteAll();
        sessions.deleteAll();
        orders.deleteAll();
        stock.deleteAll();
        users.deleteAll();
        String hash = passwords.encode(PASSWORD);
        disponent = users.save(new UserAccount("disponent", "Mette Holm", hash, Role.DISPONENT, null));
        ali = users.save(new UserAccount("ali", "Ali Hassan", hash, Role.CHAUFFOER, AARHUS));
        jonas = users.save(new UserAccount("jonas", "Jonas Berg", hash, Role.CHAUFFOER, AARHUS));
        omar = users.save(new UserAccount("omar", "Omar Farah", hash, Role.CHAUFFOER, VEJLE));
        stock.saveAll(List.of(
                new StockItem(AARHUS, "vask-8kg", "Vaskemaskine 8 kg", 100),
                new StockItem(AARHUS, "toer-9kg", "Tørretumbler 9 kg", 1),
                new StockItem(VEJLE, "vask-8kg", "Vaskemaskine 8 kg", 2)));
    }

    public Actor actor(UserAccount user) {
        return Actor.of(user);
    }

    /** En ventende ordre fra Aarhus med én vaskemaskine. */
    public DeliveryOrder pendingOrder() {
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        return orderService.createOrder(actor(disponent), new NewOrder(AARHUS, "Kunde 1", "Testvej 1",
                List.of(new NewOrder.Line("vask-8kg", 1)), start, start.plusHours(2)));
    }

    /** En ordre fra Aarhus tildelt Ali. */
    public DeliveryOrder orderAssignedToAli() {
        DeliveryOrder order = pendingOrder();
        return orderService.assignDriver(actor(disponent), order.getId(), ali.getId(), order.getVersion());
    }

    /** Registrerer Fixtures og det flytbare ur som beans i testkonteksten. */
    @TestConfiguration
    public static class Config {

        @Bean
        Fixtures fixtures(UserRepository users, SessionRepository sessions, OrderRepository orders,
                          OrderEventRepository events, StockRepository stock, OrderService orderService,
                          PasswordEncoder passwords) {
            return new Fixtures(users, sessions, orders, events, stock, orderService, passwords);
        }

        @Bean
        @Primary
        MovableClock movableClock() {
            return new MovableClock();
        }
    }
}
