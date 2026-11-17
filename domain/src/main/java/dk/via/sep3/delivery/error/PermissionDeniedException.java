package dk.via.sep3.delivery.error;

/** Logget ind, men må ikke det her. Bliver til PERMISSION_DENIED og HTTP 403. */
public class PermissionDeniedException extends RuntimeException {

    public PermissionDeniedException(String message) {
        super(message);
    }
}
