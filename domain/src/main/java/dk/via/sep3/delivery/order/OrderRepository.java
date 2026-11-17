package dk.via.sep3.delivery.order;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<DeliveryOrder, UUID> {

    // @EntityGraph henter varelinjer og chauffør i samme SQL-forespørgsel,
    // i stedet for én ekstra forespørgsel pr. ordre (N+1-problemet).
    @EntityGraph(attributePaths = {"lines", "assignedDriver"})
    List<DeliveryOrder> findAllByOrderByDeliveryWindowStartAsc();

    @EntityGraph(attributePaths = {"lines", "assignedDriver"})
    List<DeliveryOrder> findAllByAssignedDriverIdOrderByDeliveryWindowStartAsc(UUID driverId);

    List<DeliveryOrder> findAllByAssignedDriverIdAndStatus(UUID driverId, Status status);
}
