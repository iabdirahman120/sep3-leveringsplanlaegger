package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.error.InsufficientStockException;
import dk.via.sep3.delivery.error.PermissionDeniedException;
import dk.via.sep3.delivery.stock.StockRepository;
import dk.via.sep3.delivery.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** F2 og F3: en ordre må ikke overstige lagerbeholdningen. */
@SpringBootTest
@Import(Fixtures.Config.class)
class StockCheckTest {

    @Autowired OrderService orders;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderEventRepository events;
    @Autowired StockRepository stock;
    @Autowired Fixtures data;

    @BeforeEach
    void setUp() {
        data.reset();
    }

    private NewOrder order(String warehouse, NewOrder.Line... lines) {
        OffsetDateTime start = OffsetDateTime.now().plusDays(1);
        return new NewOrder(warehouse, "Kunde 1", "Testvej 1", List.of(lines), start, start.plusHours(2));
    }

    private int quantity(String warehouse, String product) {
        return stock.findByWarehouseIdAndProductId(warehouse, product).orElseThrow().getQuantity();
    }

    @Test
    void createdOrderReducesStockAndStartsTheTimeline() {
        DeliveryOrder created = orders.createOrder(data.actor(data.disponent),
                order(Fixtures.AARHUS, new NewOrder.Line("toer-9kg", 1)));

        assertEquals(Status.PENDING, created.getStatus());
        assertEquals(0, quantity(Fixtures.AARHUS, "toer-9kg"));
        assertEquals(1, events.countByOrderId(created.getId()));
    }

    @Test
    void orderLargerThanStockIsRejectedAndNothingIsSaved() {
        assertThrows(InsufficientStockException.class, () -> orders.createOrder(data.actor(data.disponent),
                order(Fixtures.AARHUS, new NewOrder.Line("toer-9kg", 2))));

        assertEquals(1, quantity(Fixtures.AARHUS, "toer-9kg"));
        assertEquals(0, orderRepository.count());
    }

    @Test
    void failingSecondLineRollsBackTheFirstLine() {
        assertThrows(InsufficientStockException.class, () -> orders.createOrder(data.actor(data.disponent),
                order(Fixtures.AARHUS, new NewOrder.Line("vask-8kg", 3), new NewOrder.Line("toer-9kg", 5))));

        // Samme transaktion: vaskemaskinerne blev talt ned og rullet tilbage igen.
        assertEquals(100, quantity(Fixtures.AARHUS, "vask-8kg"));
        assertEquals(0, orderRepository.count());
    }

    @Test
    void stockIsPerWarehouse() {
        // Vejle har kun 2 vaskemaskiner, selvom Aarhus har mange.
        assertThrows(InsufficientStockException.class, () -> orders.createOrder(data.actor(data.disponent),
                order(Fixtures.VEJLE, new NewOrder.Line("vask-8kg", 3))));
        // Og Vejle har slet ingen tørretumblere.
        assertThrows(InsufficientStockException.class, () -> orders.createOrder(data.actor(data.disponent),
                order(Fixtures.VEJLE, new NewOrder.Line("toer-9kg", 1))));
    }

    @Test
    void onlyADisponentCanCreateOrders() {
        assertThrows(PermissionDeniedException.class, () -> orders.createOrder(data.actor(data.ali),
                order(Fixtures.AARHUS, new NewOrder.Line("vask-8kg", 1))));
    }
}
