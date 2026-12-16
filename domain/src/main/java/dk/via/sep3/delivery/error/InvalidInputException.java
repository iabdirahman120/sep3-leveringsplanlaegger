package dk.via.sep3.delivery.error;

/** Input mangler eller giver ikke mening. Bliver til INVALID_ARGUMENT og HTTP 400. */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }
}
