package dk.via.sep3.delivery.error;

/** Ordren eller brugeren findes ikke. Bliver til gRPC NOT_FOUND og HTTP 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
