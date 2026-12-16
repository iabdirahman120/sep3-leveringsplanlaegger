package dk.via.sep3.delivery.error;

public class InsufficientStockException extends RuleViolationException {

    public InsufficientStockException(String message) {
        super(message);
    }
}
