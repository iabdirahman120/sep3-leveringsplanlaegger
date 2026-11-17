package dk.via.sep3.delivery.error;

/**
 * En forretningsregel er brudt: ulovlig overgang, for lidt på lager,
 * chauffør fra forkert lager. Bliver til FAILED_PRECONDITION og HTTP 422.
 */
public class RuleViolationException extends RuntimeException {

    public RuleViolationException(String message) {
        super(message);
    }
}
