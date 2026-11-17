package dk.via.sep3.delivery.order;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<DeliveryOrder, UUID> {

    /**
     * Ordrelisten med filtre (F13) og ejerskab (I4) i én forespørgsel.
     * Et parameter, der er null, betyder "filtrér ikke på det". driverId er
     * kun sat for en chauffør, så han kun får sine egne.
     * @EntityGraph henter varelinjer og chauffør i samme SQL-forespørgsel,
     * i stedet for én ekstra forespørgsel pr. ordre (N+1-problemet).
     */
    @EntityGraph(attributePaths = {"lines", "assignedDriver"})
    @Query("""
            select o from DeliveryOrder o
            where o.status in :statuses
              and (:warehouseId is null or o.warehouseId = :warehouseId)
              and (:driverId is null or o.assignedDriver.id = :driverId)
            order by o.deliveryWindowStart""")
    List<DeliveryOrder> search(@Param("statuses") Collection<Status> statuses,
                               @Param("warehouseId") String warehouseId,
                               @Param("driverId") UUID driverId);

    List<DeliveryOrder> findAllByAssignedDriverIdAndStatus(UUID driverId, Status status);
}
