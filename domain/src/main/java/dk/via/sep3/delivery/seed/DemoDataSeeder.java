package dk.via.sep3.delivery.seed;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.order.DeliveryOrder;
import dk.via.sep3.delivery.order.NewOrder;
import dk.via.sep3.delivery.order.OrderService;
import dk.via.sep3.delivery.order.Status;
import dk.via.sep3.delivery.stock.StockItem;
import dk.via.sep3.delivery.stock.StockRepository;
import dk.via.sep3.delivery.user.Role;
import dk.via.sep3.delivery.user.UserAccount;
import dk.via.sep3.delivery.user.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Opdigtede demodata. Ingen rigtige kunder, adresser eller ordrer fra
 * Skousen må ligge i repoet, se SEP3 - Data og GDPR.
 *
 * Demo-brugere (alle med adgangskoden "demo123"):
 *   disponent  Mette Holm, disponent, ser alle lagre
 *   ali        Ali Hassan, chauffør, lager-aarhus
 *   jonas      Jonas Berg, chauffør, lager-aarhus
 *   omar       Omar Farah, chauffør, lager-vejle
 *   sofie      Sofie Lund, chauffør, lager-vejle
 *
 * Ordrerne oprettes gennem OrderService, så de går gennem de samme regler
 * som i drift: lageret tælles ned, og tidslinjen får sine hændelser.
 */
@Component
@ConditionalOnProperty(name = "demo.seed", havingValue = "true", matchIfMissing = true)
public class DemoDataSeeder implements CommandLineRunner {

    public static final String DEMO_PASSWORD = "demo123";
    private static final String AARHUS = "lager-aarhus";
    private static final String VEJLE = "lager-vejle";
    private static final ZoneId ZONE = ZoneId.of("Europe/Copenhagen");

    private final UserRepository users;
    private final StockRepository stock;
    private final OrderService orders;
    private final PasswordEncoder passwords;

    public DemoDataSeeder(UserRepository users, StockRepository stock, OrderService orders, PasswordEncoder passwords) {
        this.users = users;
        this.stock = stock;
        this.orders = orders;
        this.passwords = passwords;
    }

    @Override
    public void run(String... args) {
        if (users.count() > 0) {
            return;
        }
        String hash = passwords.encode(DEMO_PASSWORD);
        Actor mette = Actor.of(users.save(new UserAccount("disponent", "Mette Holm", hash, Role.DISPONENT, null)));
        UserAccount ali = users.save(new UserAccount("ali", "Ali Hassan", hash, Role.CHAUFFOER, AARHUS));
        UserAccount jonas = users.save(new UserAccount("jonas", "Jonas Berg", hash, Role.CHAUFFOER, AARHUS));
        UserAccount omar = users.save(new UserAccount("omar", "Omar Farah", hash, Role.CHAUFFOER, VEJLE));
        users.save(new UserAccount("sofie", "Sofie Lund", hash, Role.CHAUFFOER, VEJLE));

        stock.saveAll(List.of(
                new StockItem(AARHUS, "vask-8kg", "Vaskemaskine 8 kg", 8),
                new StockItem(AARHUS, "koel-186", "Køle-fryseskab 186 cm", 4),
                new StockItem(AARHUS, "opvask-60", "Opvaskemaskine 60 cm", 3),
                new StockItem(AARHUS, "toer-9kg", "Tørretumbler 9 kg", 1),
                new StockItem(AARHUS, "induktion", "Induktionskomfur", 3),
                new StockItem(VEJLE, "vask-8kg", "Vaskemaskine 8 kg", 4),
                new StockItem(VEJLE, "toer-9kg", "Tørretumbler 9 kg", 5),
                new StockItem(VEJLE, "induktion", "Induktionskomfur", 2),
                new StockItem(VEJLE, "koel-186", "Køle-fryseskab 186 cm", 1)));

        LocalDate today = LocalDate.now(ZONE);
        LocalDate tomorrow = today.plusDays(1);

        // Aarhus
        DeliveryOrder o1 = create(mette, AARHUS, "Kunde 1001", "Testvej 1, 8000 Aarhus C", "vask-8kg", tomorrow, 8);
        orders.assignDriver(mette, o1.getId(), ali.getId(), o1.getVersion());
        create(mette, AARHUS, "Kunde 1002", "Prøvegade 12, 8200 Aarhus N", "koel-186", tomorrow, 10);
        DeliveryOrder o3 = create(mette, AARHUS, "Kunde 1003", "Eksempelvej 7, 8210 Aarhus V", "opvask-60", today, 12);
        o3 = orders.assignDriver(mette, o3.getId(), ali.getId(), o3.getVersion());
        o3 = drive(ali, o3, Status.PICKED_UP);
        drive(ali, o3, Status.IN_TRANSIT);
        // Vinduet var i går, og den er ikke leveret: tæller som forsinket på dashboardet.
        DeliveryOrder o4 = create(mette, AARHUS, "Kunde 1004", "Demoallé 3, 8260 Viby J", "vask-8kg", today.minusDays(1), 9);
        orders.assignDriver(mette, o4.getId(), jonas.getId(), o4.getVersion());
        DeliveryOrder o5 = create(mette, AARHUS, "Kunde 1005", "Fiktivvej 22, 8000 Aarhus C", "induktion", today, 8);
        o5 = orders.assignDriver(mette, o5.getId(), jonas.getId(), o5.getVersion());
        o5 = drive(jonas, o5, Status.PICKED_UP);
        o5 = drive(jonas, o5, Status.IN_TRANSIT);
        orders.transition(Actor.of(jonas), o5.getId(), Status.DELIVERED, o5.getVersion(), "Kunde 1005");

        // Vejle
        create(mette, VEJLE, "Kunde 2001", "Opdigtet Vej 4, 7100 Vejle", "toer-9kg", tomorrow, 9);
        DeliveryOrder o7 = create(mette, VEJLE, "Kunde 2002", "Skabelonvej 9, 7100 Vejle", "induktion", tomorrow, 13);
        orders.assignDriver(mette, o7.getId(), omar.getId(), o7.getVersion());
        DeliveryOrder o8 = create(mette, VEJLE, "Kunde 2003", "Pladsholder 15, 7120 Vejle Ø", "vask-8kg", today, 10);
        o8 = orders.assignDriver(mette, o8.getId(), omar.getId(), o8.getVersion());
        o8 = drive(omar, o8, Status.PICKED_UP);
        drive(omar, o8, Status.FAILED);
    }

    private DeliveryOrder create(Actor by, String warehouse, String customer, String address, String product,
                                 LocalDate day, int hour) {
        OffsetDateTime start = day.atTime(LocalTime.of(hour, 0)).atZone(ZONE).toOffsetDateTime();
        return orders.createOrder(by, new NewOrder(warehouse, customer, address,
                List.of(new NewOrder.Line(product, 1)), start, start.plusHours(2)));
    }

    private DeliveryOrder drive(UserAccount driver, DeliveryOrder order, Status to) {
        return orders.transition(Actor.of(driver), order.getId(), to, order.getVersion(), null);
    }
}
