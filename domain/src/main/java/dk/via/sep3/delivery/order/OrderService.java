package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.error.InvalidInputException;
import dk.via.sep3.delivery.error.InvalidTransitionException;
import dk.via.sep3.delivery.error.NotFoundException;
import dk.via.sep3.delivery.error.PermissionDeniedException;
import dk.via.sep3.delivery.error.RuleViolationException;
import dk.via.sep3.delivery.error.StaleVersionException;
import dk.via.sep3.delivery.stock.StockService;
import dk.via.sep3.delivery.user.Role;
import dk.via.sep3.delivery.user.UserAccount;
import dk.via.sep3.delivery.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Alle regler om ordrer. Hver skrivning er én transaktion: tjek af rolle,
 * ejerskab, version og statusmaskine, selve ændringen og hændelsen i
 * tidslinjen sker samlet, eller slet ikke.
 */
@Service
public class OrderService {

    private final OrderRepository orders;
    private final OrderEventRepository events;
    private final StockService stock;
    private final UserRepository users;

    public OrderService(OrderRepository orders, OrderEventRepository events, StockService stock, UserRepository users) {
        this.orders = orders;
        this.events = events;
        this.stock = stock;
        this.users = users;
    }

    public List<DeliveryOrder> listOrders(Actor actor) {
        return listOrders(actor, Set.of(), null);
    }

    /**
     * F13: filtrér på status og lager. Tomme filtre betyder alle.
     * En chauffør får kun sine egne ordrer, uanset hvad C# beder om (I4).
     */
    @Transactional(readOnly = true)
    public List<DeliveryOrder> listOrders(Actor actor, Set<Status> statuses, String warehouseId) {
        Set<Status> wanted = statuses.isEmpty() ? EnumSet.allOf(Status.class) : statuses;
        String warehouse = warehouseId == null || warehouseId.isBlank() ? null : warehouseId;
        UUID onlyDriver = actor.isDisponent() ? null : actor.userId();
        return orders.search(wanted, warehouse, onlyDriver);
    }

    /** Ejerskabstjekket (krav I4). Alle læsninger og skrivninger går herigennem. */
    @Transactional(readOnly = true)
    public DeliveryOrder getOrder(Actor actor, UUID id) {
        DeliveryOrder order = orders.findById(id)
                .orElseThrow(() -> new NotFoundException("Ordren " + id + " findes ikke"));
        if (!actor.isDisponent() && !order.isAssignedTo(actor.userId())) {
            throw new PermissionDeniedException("Ordren er ikke tildelt dig");
        }
        return order;
    }

    @Transactional(readOnly = true)
    public List<OrderEventEntity> timeline(Actor actor, UUID id) {
        getOrder(actor, id);
        return events.findAllByOrderIdOrderByOccurredAtAsc(id);
    }

    @Transactional(readOnly = true)
    public Set<Status> allowedTransitions(Actor actor, UUID id) {
        return StatusMachine.allowedFor(actor.role(), getOrder(actor, id).getStatus());
    }

    /** F2 og F3: opret ordre og tæl lageret ned i samme transaktion. */
    @Transactional
    public DeliveryOrder createOrder(Actor actor, NewOrder input) {
        actor.requireDisponent();
        input.validate();
        List<OrderLine> lines = stock.reserve(input.warehouseId(), input.lines());
        DeliveryOrder order = orders.save(new DeliveryOrder(input.warehouseId(), input.customerName().trim(),
                input.address().trim(), lines, input.windowStart(), input.windowEnd()));
        events.save(new OrderEventEntity(order.getId(), null, Status.PENDING, actor, "Ordre oprettet"));
        return order;
    }

    /**
     * Statusskift. Rækkefølgen af tjek bestemmer fejlkoden:
     * ejerskab (403), version (409), statusmaskine (422), rolle (403).
     */
    @Transactional
    public DeliveryOrder transition(Actor actor, UUID id, Status to, long expectedVersion, String receivedBy) {
        DeliveryOrder order = getOrder(actor, id);
        requireVersion(order, expectedVersion);
        Status from = order.getStatus();
        if (!StatusMachine.canTransition(from, to)) {
            throw new InvalidTransitionException(from, to);
        }
        if (!StatusMachine.roleMay(actor.role(), to)) {
            throw new PermissionDeniedException("Rollen " + actor.role() + " må ikke flytte en ordre til " + to);
        }

        String note = null;
        switch (to) {
            case ASSIGNED -> throw new RuleViolationException("Tildeling kræver en chauffør. Brug tildel chauffør");
            case PENDING -> {
                note = "Chauffør fjernet: " + order.getAssignedDriver().getDisplayName();
                order.release();
            }
            case DELIVERED -> {
                // F7: leveringsbevis. Uden modtagerens navn ingen levering.
                if (receivedBy == null || receivedBy.isBlank()) {
                    throw new InvalidInputException("Modtagerens navn skal udfyldes ved levering");
                }
                note = "Modtaget af " + receivedBy.trim();
                order.deliver(receivedBy.trim());
            }
            default -> order.moveTo(to);
        }
        events.save(new OrderEventEntity(id, from, to, actor, note));
        // saveAndFlush sender UPDATE ... WHERE version = ? nu, så en samtidig
        // skrivning opdages her og ikke først ved commit.
        return orders.saveAndFlush(order);
    }

    /** F4: kun aktive chauffører fra ordrens eget lager. */
    @Transactional
    public DeliveryOrder assignDriver(Actor actor, UUID orderId, UUID driverId, long expectedVersion) {
        actor.requireDisponent();
        DeliveryOrder order = getOrder(actor, orderId);
        requireVersion(order, expectedVersion);
        UserAccount driver = users.findById(driverId)
                .filter(u -> u.getRole() == Role.CHAUFFOER)
                .orElseThrow(() -> new NotFoundException("Chaufføren findes ikke"));
        if (!driver.isActive()) {
            throw new RuleViolationException(driver.getDisplayName() + " er deaktiveret");
        }
        if (!order.getWarehouseId().equals(driver.getWarehouseId())) {
            throw new RuleViolationException(driver.getDisplayName() + " hører til " + driver.getWarehouseId()
                    + ", men ordren skal fra " + order.getWarehouseId());
        }
        Status from = order.getStatus();
        order.assignTo(driver);
        events.save(new OrderEventEntity(orderId, from, Status.ASSIGNED, actor, "Tildelt " + driver.getDisplayName()));
        return orders.saveAndFlush(order);
    }

    /**
     * F10: kaldes af UserService.deactivateDriver inde i dens transaktion.
     * Kun ASSIGNED frigives. En ordre, der allerede er hentet, står i bilen og
     * kan ikke gå tilbage til PENDING ifølge statusmaskinen.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> releaseOrdersOf(Actor actor, UserAccount driver) {
        List<UUID> released = new ArrayList<>();
        for (DeliveryOrder order : orders.findAllByAssignedDriverIdAndStatus(driver.getId(), Status.ASSIGNED)) {
            order.release();
            events.save(new OrderEventEntity(order.getId(), Status.ASSIGNED, Status.PENDING, actor,
                    "Frigivet: " + driver.getDisplayName() + " er deaktiveret"));
            released.add(order.getId());
        }
        return released;
    }

    private static void requireVersion(DeliveryOrder order, long expectedVersion) {
        if (order.getVersion() != expectedVersion) {
            throw new StaleVersionException(expectedVersion, order.getVersion());
        }
    }
}
