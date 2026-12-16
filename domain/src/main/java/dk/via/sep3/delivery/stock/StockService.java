package dk.via.sep3.delivery.stock;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.error.InsufficientStockException;
import dk.via.sep3.delivery.order.NewOrder;
import dk.via.sep3.delivery.order.OrderLine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class StockService {

    private final StockRepository stock;

    public StockService(StockRepository stock) {
        this.stock = stock;
    }

    @Transactional(readOnly = true)
    public List<StockItem> listStock(Actor actor, String warehouseId) {
        actor.requireDisponent();
        return warehouseId == null || warehouseId.isBlank()
                ? stock.findAllByOrderByWarehouseIdAscProductNameAsc()
                : stock.findAllByWarehouseIdOrderByProductNameAsc(warehouseId);
    }

    /**
     * Tæller lageret ned for hver linje. MANDATORY betyder, at metoden kun må
     * kaldes inde i en transaktion, der allerede kører: ordrens. Fejler linje 2,
     * rulles nedskrivningen af linje 1 tilbage sammen med ordren.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<OrderLine> reserve(String warehouseId, List<NewOrder.Line> lines) {
        List<OrderLine> reserved = new ArrayList<>();
        for (NewOrder.Line line : lines) {
            StockItem item = stock.findByWarehouseIdAndProductId(warehouseId, line.productId())
                    .orElseThrow(() -> new InsufficientStockException(
                            "Varen " + line.productId() + " findes ikke på " + warehouseId));
            item.take(line.quantity());
            reserved.add(new OrderLine(item.getProductId(), item.getProductName(), line.quantity()));
        }
        return reserved;
    }
}
