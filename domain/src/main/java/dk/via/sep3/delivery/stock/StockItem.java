package dk.via.sep3.delivery.stock;

import dk.via.sep3.delivery.error.InsufficientStockException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.hibernate.annotations.Check;

import java.util.UUID;

/**
 * Beholdningen af én vare på ét lager. Bevidst minimal: ingen varetabel,
 * ingen reservationer, kun et antal der tælles ned, når en ordre oprettes.
 */
@Entity
@Table(name = "stock", uniqueConstraints = @UniqueConstraint(columnNames = {"warehouse_id", "product_id"}))
// Bagstopper: databasen nægter et negativt lager.
@Check(constraints = "quantity >= 0")
public class StockItem {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String warehouseId;

    @Column(nullable = false)
    private String productId;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private int quantity;

    // To disponenter, der tager den sidste vaskemaskine samtidig: den ene
    // skrivning afvises, ellers ville begge læse 1 og begge skrive 0.
    @Version
    private long version;

    protected StockItem() {
    }

    public StockItem(String warehouseId, String productId, String productName, int quantity) {
        this.id = UUID.randomUUID();
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.productName = productName;
        this.quantity = quantity;
    }

    public void take(int amount) {
        if (amount > quantity) {
            throw new InsufficientStockException("Ikke nok på lager: " + productName + " (" + quantity
                    + " på " + warehouseId + ", " + amount + " bestilt)");
        }
        quantity -= amount;
    }

    public String getWarehouseId() {
        return warehouseId;
    }

    public String getProductId() {
        return productId;
    }

    public String getProductName() {
        return productName;
    }

    public int getQuantity() {
        return quantity;
    }
}
