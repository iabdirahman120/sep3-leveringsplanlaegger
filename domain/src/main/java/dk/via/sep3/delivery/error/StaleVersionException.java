package dk.via.sep3.delivery.error;

/** Klienten handlede på en gammel version af ordren. Bliver til ABORTED og HTTP 409. */
public class StaleVersionException extends RuntimeException {

    public StaleVersionException(long expected, long actual) {
        super("Ordren er ændret af en anden (forventet version " + expected + ", aktuel " + actual + "). Genindlæs");
    }
}
