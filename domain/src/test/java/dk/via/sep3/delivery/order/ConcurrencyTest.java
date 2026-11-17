package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.error.StaleVersionException;
import dk.via.sep3.delivery.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * I3: ændrer to brugere den samme ordre samtidig, lykkes præcis én skrivning,
 * og tidslinjen får præcis én hændelse.
 */
@SpringBootTest
@Import(Fixtures.Config.class)
class ConcurrencyTest {

    @Autowired OrderService orders;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderEventRepository events;
    @Autowired Fixtures data;

    @BeforeEach
    void setUp() {
        data.reset();
    }

    @Test
    void secondWriteWithTheSameVersionIsRejected() {
        DeliveryOrder order = data.pendingOrder();
        long seenVersion = order.getVersion();

        orders.assignDriver(data.actor(data.disponent), order.getId(), data.ali.getId(), seenVersion);
        assertThrows(StaleVersionException.class, () ->
                orders.assignDriver(data.actor(data.disponent), order.getId(), data.jonas.getId(), seenVersion));

        assertEquals(data.ali.getId(), orderRepository.findById(order.getId()).orElseThrow().getAssignedDriver().getId());
        assertEquals(2, events.countByOrderId(order.getId()));
    }

    @Test
    void twoParallelWritesWithTheSameVersionGiveExactlyOneSuccessAndOneEvent() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // Gentaget, så trådene med stor sandsynlighed rammer hinanden midt i transaktionen.
            for (int round = 0; round < 20; round++) {
                DeliveryOrder order = data.pendingOrder();
                UUID id = order.getId();
                long version = order.getVersion();
                long eventsBefore = events.countByOrderId(id);
                CountDownLatch start = new CountDownLatch(1);

                Callable<DeliveryOrder> anna = () -> {
                    start.await();
                    return orders.assignDriver(data.actor(data.disponent), id, data.ali.getId(), version);
                };
                Callable<DeliveryOrder> bo = () -> {
                    start.await();
                    return orders.assignDriver(data.actor(data.disponent), id, data.jonas.getId(), version);
                };
                List<Future<DeliveryOrder>> results = List.of(pool.submit(anna), pool.submit(bo));
                start.countDown();

                int succeeded = 0;
                int rejected = 0;
                for (Future<DeliveryOrder> result : results) {
                    try {
                        result.get();
                        succeeded++;
                    } catch (ExecutionException e) {
                        Throwable cause = e.getCause();
                        assertTrue(cause instanceof StaleVersionException
                                        || cause instanceof ObjectOptimisticLockingFailureException,
                                "Uventet fejl: " + cause);
                        rejected++;
                    }
                }

                assertEquals(1, succeeded, "runde " + round);
                assertEquals(1, rejected, "runde " + round);
                assertEquals(eventsBefore + 1, events.countByOrderId(id), "runde " + round);
                assertEquals(version + 1, orderRepository.findById(id).orElseThrow().getVersion());
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
