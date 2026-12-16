package dk.via.sep3.delivery.stock;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockRepository extends JpaRepository<StockItem, UUID> {

    Optional<StockItem> findByWarehouseIdAndProductId(String warehouseId, String productId);

    List<StockItem> findAllByOrderByWarehouseIdAscProductNameAsc();

    List<StockItem> findAllByWarehouseIdOrderByProductNameAsc(String warehouseId);
}
