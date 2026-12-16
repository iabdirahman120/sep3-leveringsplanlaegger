package dk.via.sep3.delivery.order;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * En varelinje på en ordre. Embeddable: den har intet eget id og lever kun
 * som en del af ordren, i tabellen order_lines. Navnet kopieres fra lageret,
 * så ordren stadig giver mening, hvis varen senere omdøbes.
 */
@Embeddable
public class OrderLine {

    @Column(nullable = false)
    private String productId;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private int quantity;

    protected OrderLine() {
    }

    public OrderLine(String productId, String productName, int quantity) {
        this.productId = productId;
        this.productName = productName;
        this.quantity = quantity;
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
