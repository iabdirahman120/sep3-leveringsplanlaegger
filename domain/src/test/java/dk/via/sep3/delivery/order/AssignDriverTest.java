package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.error.RuleViolationException;
import dk.via.sep3.delivery.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** F4: kun chauffører fra ordrens eget lager, og kun gennem statusmaskinen. */
@SpringBootTest
@Import(Fixtures.Config.class)
class AssignDriverTest {

    @Autowired OrderService orders;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderEventRepository events;
    @Autowired Fixtures data;

    @BeforeEach
    void setUp() {
        data.reset();
    }

    @Test
    void driverFromTheSameWarehouseIsAssignedAndLogged() {
        DeliveryOrder order = data.pendingOrder();

        DeliveryOrder assigned = orders.assignDriver(data.actor(data.disponent), order.getId(), data.ali.getId(), order.getVersion());

        assertEquals(Status.ASSIGNED, assigned.getStatus());
        assertEquals(data.ali.getId(), assigned.getAssignedDriver().getId());
        assertEquals(order.getVersion() + 1, assigned.getVersion());
        List<OrderEventEntity> timeline = events.findAllByOrderIdOrderByOccurredAtAsc(order.getId());
        assertEquals(Status.ASSIGNED, timeline.get(timeline.size() - 1).getToStatus());
    }

    @Test
    void driverFromAnotherWarehouseIsRejected() {
        DeliveryOrder order = data.pendingOrder();

        assertThrows(RuleViolationException.class, () ->
                orders.assignDriver(data.actor(data.disponent), order.getId(), data.omar.getId(), order.getVersion()));

        DeliveryOrder unchanged = orderRepository.findById(order.getId()).orElseThrow();
        assertEquals(Status.PENDING, unchanged.getStatus());
        assertEquals(1, events.countByOrderId(order.getId()));
    }

    @Test
    void failedOrderCanBeAssignedAgainWithoutLosingHistory() {
        DeliveryOrder order = data.orderAssignedToAli();
        order = orders.transition(data.actor(data.ali), order.getId(), Status.PICKED_UP, order.getVersion(), null);
        order = orders.transition(data.actor(data.ali), order.getId(), Status.FAILED, order.getVersion(), null);

        DeliveryOrder again = orders.assignDriver(data.actor(data.disponent), order.getId(), data.jonas.getId(), order.getVersion());

        assertEquals(Status.ASSIGNED, again.getStatus());
        assertEquals(data.jonas.getId(), again.getAssignedDriver().getId());
        // F11: det mislykkede forsøg står stadig i tidslinjen, så det kan tælles bagefter.
        List<Status> steps = events.findAllByOrderIdOrderByOccurredAtAsc(order.getId()).stream()
                .map(OrderEventEntity::getToStatus).toList();
        assertEquals(List.of(Status.PENDING, Status.ASSIGNED, Status.PICKED_UP, Status.FAILED, Status.ASSIGNED), steps);
    }

    @Test
    void assignedCannotBeSetWithoutADriver() {
        DeliveryOrder order = data.pendingOrder();
        assertThrows(RuleViolationException.class, () ->
                orders.transition(data.actor(data.disponent), order.getId(), Status.ASSIGNED, order.getVersion(), null));
    }
}
