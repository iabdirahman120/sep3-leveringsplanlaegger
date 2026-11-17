package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.error.InvalidInputException;
import dk.via.sep3.delivery.error.PermissionDeniedException;
import dk.via.sep3.delivery.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** I4 og F5 til F7: en chauffør ser og ændrer kun sine egne ordrer. */
@SpringBootTest
@Import(Fixtures.Config.class)
class OwnershipTest {

    @Autowired OrderService orders;
    @Autowired OrderEventRepository events;
    @Autowired Fixtures data;

    @BeforeEach
    void setUp() {
        data.reset();
    }

    @Test
    void driverListsOnlyOwnOrders() {
        DeliveryOrder alis = data.orderAssignedToAli();
        data.pendingOrder();

        List<DeliveryOrder> seenByAli = orders.listOrders(data.actor(data.ali));
        assertEquals(List.of(alis.getId()), seenByAli.stream().map(DeliveryOrder::getId).toList());
        assertEquals(0, orders.listOrders(data.actor(data.jonas)).size());
        assertEquals(2, orders.listOrders(data.actor(data.disponent)).size());
    }

    @Test
    void driverCannotReadOrChangeAnotherDriversOrder() {
        DeliveryOrder alis = data.orderAssignedToAli();
        long eventsBefore = events.countByOrderId(alis.getId());

        assertThrows(PermissionDeniedException.class, () -> orders.getOrder(data.actor(data.jonas), alis.getId()));
        assertThrows(PermissionDeniedException.class, () -> orders.timeline(data.actor(data.jonas), alis.getId()));
        assertThrows(PermissionDeniedException.class, () ->
                orders.transition(data.actor(data.jonas), alis.getId(), Status.PICKED_UP, alis.getVersion(), null));

        assertEquals(eventsBefore, events.countByOrderId(alis.getId()));
    }

    @Test
    void driverCannotCreateOrAssign() {
        DeliveryOrder order = data.pendingOrder();
        assertThrows(PermissionDeniedException.class, () ->
                orders.assignDriver(data.actor(data.ali), order.getId(), data.ali.getId(), order.getVersion()));
    }

    @Test
    void driverCannotUseDisponentTransitions() {
        DeliveryOrder alis = data.orderAssignedToAli();
        // ASSIGNED -> CANCELLED er lovligt i statusmaskinen, men ikke for en chauffør
        assertThrows(PermissionDeniedException.class, () ->
                orders.transition(data.actor(data.ali), alis.getId(), Status.CANCELLED, alis.getVersion(), null));
    }

    @Test
    void driverSeesOnlyDriverButtons() {
        DeliveryOrder alis = data.orderAssignedToAli();
        assertEquals(Set.of(Status.PICKED_UP), orders.allowedTransitions(data.actor(data.ali), alis.getId()));
        assertEquals(Set.of(Status.PENDING, Status.CANCELLED),
                orders.allowedTransitions(data.actor(data.disponent), alis.getId()));
    }

    @Test
    void deliveryRequiresRecipientName() {
        DeliveryOrder order = data.orderAssignedToAli();
        order = orders.transition(data.actor(data.ali), order.getId(), Status.PICKED_UP, order.getVersion(), null);
        DeliveryOrder inTransit = orders.transition(data.actor(data.ali), order.getId(), Status.IN_TRANSIT, order.getVersion(), null);

        assertThrows(InvalidInputException.class, () ->
                orders.transition(data.actor(data.ali), inTransit.getId(), Status.DELIVERED, inTransit.getVersion(), "  "));

        DeliveryOrder delivered = orders.transition(data.actor(data.ali), inTransit.getId(), Status.DELIVERED,
                inTransit.getVersion(), "Hanne Kunde");
        assertEquals(Status.DELIVERED, delivered.getStatus());
        assertEquals("Hanne Kunde", delivered.getReceivedBy());
    }
}
