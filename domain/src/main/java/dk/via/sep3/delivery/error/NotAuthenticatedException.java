package dk.via.sep3.delivery.error;

/** Ingen gyldig session. Bliver til UNAUTHENTICATED og HTTP 401. */
public class NotAuthenticatedException extends RuntimeException {

    public NotAuthenticatedException(String message) {
        super(message);
    }
}
