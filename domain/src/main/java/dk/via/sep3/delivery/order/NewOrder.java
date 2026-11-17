package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.error.InvalidInputException;

import java.time.OffsetDateTime;
import java.util.List;

/** Det, disponenten udfylder i formularen. Valideres her, før lageret røres. */
public record NewOrder(String warehouseId, String customerName, String address, List<Line> lines,
                       OffsetDateTime windowStart, OffsetDateTime windowEnd) {

    public record Line(String productId, int quantity) {
    }

    public void validate() {
        if (isBlank(warehouseId) || isBlank(customerName) || isBlank(address)) {
            throw new InvalidInputException("Lager, kunde og adresse skal udfyldes");
        }
        if (lines == null || lines.isEmpty()) {
            throw new InvalidInputException("Ordren skal have mindst én varelinje");
        }
        if (lines.stream().anyMatch(l -> isBlank(l.productId()) || l.quantity() <= 0)) {
            throw new InvalidInputException("Hver varelinje skal have en vare og et antal over 0");
        }
        if (windowStart == null || windowEnd == null || !windowEnd.isAfter(windowStart)) {
            throw new InvalidInputException("Leveringsvinduet skal slutte efter det starter");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
