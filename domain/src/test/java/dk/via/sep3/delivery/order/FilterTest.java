package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** F13: filtrering på status og lager, uden at ejerskabet (I4) brydes. */
@SpringBootTest
@Import(Fixtures.Config.class)
class FilterTest {

    @Autowired OrderService orders;
    @Autowired Fixtures data;

    private DeliveryOrder alis;
    private DeliveryOrder vejle;

    @BeforeEach
    void setUp() {
        data.reset();
        data.pendingOrder();
        alis = data.orderAssignedToAli();
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        vejle = orders.createOrder(data.actor(data.disponent), new NewOrder(Fixtures.VEJLE, "Kunde 2", "Vejlevej 1",
                List.of(new NewOrder.Line("vask-8kg", 1)), start, start.plusHours(2)));
    }

    @Test
    void noFiltersGivesEverything() {
        assertEquals(3, orders.listOrders(data.actor(data.disponent), Set.of(), null).size());
    }

    @Test
    void filterOnStatus() {
        assertEquals(List.of(alis.getId()), ids(orders.listOrders(data.actor(data.disponent), Set.of(Status.ASSIGNED), null)));
        assertEquals(2, orders.listOrders(data.actor(data.disponent), Set.of(Status.PENDING), "").size());
    }

    @Test
    void filterOnWarehouseAndStatusTogether() {
        assertEquals(List.of(vejle.getId()),
                ids(orders.listOrders(data.actor(data.disponent), Set.of(Status.PENDING), Fixtures.VEJLE)));
        assertEquals(0, orders.listOrders(data.actor(data.disponent), Set.of(Status.ASSIGNED), Fixtures.VEJLE).size());
    }

    @Test
    void driverStillOnlySeesOwnOrdersWhenFiltering() {
        assertEquals(List.of(alis.getId()), ids(orders.listOrders(data.actor(data.ali), Set.of(), Fixtures.AARHUS)));
        assertEquals(0, orders.listOrders(data.actor(data.jonas), Set.of(Status.ASSIGNED), null).size());
    }

    private static List<java.util.UUID> ids(List<DeliveryOrder> list) {
        return list.stream().map(DeliveryOrder::getId).toList();
    }
}
