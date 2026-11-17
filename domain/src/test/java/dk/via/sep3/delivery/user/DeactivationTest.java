package dk.via.sep3.delivery.user;

import dk.via.sep3.delivery.auth.AuthService;
import dk.via.sep3.delivery.error.NotAuthenticatedException;
import dk.via.sep3.delivery.error.PermissionDeniedException;
import dk.via.sep3.delivery.error.RuleViolationException;
import dk.via.sep3.delivery.order.DeliveryOrder;
import dk.via.sep3.delivery.order.OrderEventEntity;
import dk.via.sep3.delivery.order.OrderEventRepository;
import dk.via.sep3.delivery.order.OrderRepository;
import dk.via.sep3.delivery.order.OrderService;
import dk.via.sep3.delivery.order.Status;
import dk.via.sep3.delivery.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** F10 og I5: deaktivering lukker adgangen med det samme og frigiver ordrer. */
@SpringBootTest
@Import(Fixtures.Config.class)
class DeactivationTest {

    @Autowired UserService userService;
    @Autowired AuthService auth;
    @Autowired OrderService orderService;
    @Autowired OrderRepository orders;
    @Autowired OrderEventRepository events;
    @Autowired Fixtures data;

    @BeforeEach
    void setUp() {
        data.reset();
    }

    @Test
    void deactivatedDriverIsRejectedOnTheNextCall() {
        String phone = auth.login("ali", Fixtures.PASSWORD).getToken();
        String laptop = auth.login("ali", Fixtures.PASSWORD).getToken();

        UserService.Deactivation result = userService.deactivateDriver(data.actor(data.disponent), data.ali.getId());

        assertEquals(2, result.sessionsDeleted());
        assertThrows(NotAuthenticatedException.class, () -> auth.authenticate(phone));
        assertThrows(NotAuthenticatedException.class, () -> auth.authenticate(laptop));
        assertThrows(NotAuthenticatedException.class, () -> auth.login("ali", Fixtures.PASSWORD));
    }

    @Test
    void assignedOrdersAreReleasedWithAnEventButPickedUpOrdersStay() {
        DeliveryOrder waiting = data.orderAssignedToAli();
        DeliveryOrder inTruck = data.orderAssignedToAli();
        orderService.transition(data.actor(data.ali), inTruck.getId(), Status.PICKED_UP, inTruck.getVersion(), null);

        UserService.Deactivation result = userService.deactivateDriver(data.actor(data.disponent), data.ali.getId());

        assertEquals(List.of(waiting.getId()), result.releasedOrderIds());
        DeliveryOrder released = orders.findById(waiting.getId()).orElseThrow();
        assertEquals(Status.PENDING, released.getStatus());
        assertNull(released.getAssignedDriver());
        List<OrderEventEntity> timeline = events.findAllByOrderIdOrderByOccurredAtAsc(waiting.getId());
        OrderEventEntity last = timeline.get(timeline.size() - 1);
        assertEquals(Status.ASSIGNED, last.getFromStatus());
        assertEquals(Status.PENDING, last.getToStatus());
        assertEquals("Mette Holm", last.getActorName());

        assertEquals(Status.PICKED_UP, orders.findById(inTruck.getId()).orElseThrow().getStatus());
    }

    @Test
    void deactivatedDriverCannotBeAssigned() {
        userService.deactivateDriver(data.actor(data.disponent), data.ali.getId());
        DeliveryOrder order = data.pendingOrder();
        assertThrows(RuleViolationException.class, () ->
                orderService.assignDriver(data.actor(data.disponent), order.getId(), data.ali.getId(), order.getVersion()));
    }

    @Test
    void onlyADisponentCanDeactivate() {
        assertThrows(PermissionDeniedException.class, () ->
                userService.deactivateDriver(data.actor(data.jonas), data.ali.getId()));
    }
}
