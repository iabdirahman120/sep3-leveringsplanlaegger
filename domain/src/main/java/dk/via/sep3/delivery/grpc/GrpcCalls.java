package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.error.InvalidInputException;
import dk.via.sep3.delivery.error.NotAuthenticatedException;
import dk.via.sep3.delivery.error.NotFoundException;
import dk.via.sep3.delivery.error.PermissionDeniedException;
import dk.via.sep3.delivery.error.RuleViolationException;
import dk.via.sep3.delivery.error.StaleVersionException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.function.Supplier;

/** Fælles for alle gRPC-services: domænefejl bliver til gRPC-statuskoder. */
final class GrpcCalls {

    private static final Logger log = LoggerFactory.getLogger(GrpcCalls.class);

    private GrpcCalls() {
    }

    static <T> void respond(StreamObserver<T> observer, Supplier<T> call) {
        try {
            observer.onNext(call.get());
            observer.onCompleted();
        } catch (NotAuthenticatedException e) {
            observer.onError(error(Status.UNAUTHENTICATED, e.getMessage()));
        } catch (PermissionDeniedException e) {
            observer.onError(error(Status.PERMISSION_DENIED, e.getMessage()));
        } catch (NotFoundException e) {
            observer.onError(error(Status.NOT_FOUND, e.getMessage()));
        } catch (InvalidInputException e) {
            observer.onError(error(Status.INVALID_ARGUMENT, e.getMessage()));
        } catch (RuleViolationException e) {
            observer.onError(error(Status.FAILED_PRECONDITION, e.getMessage()));
        } catch (StaleVersionException e) {
            observer.onError(error(Status.ABORTED, e.getMessage()));
        } catch (ObjectOptimisticLockingFailureException e) {
            // @Version fangede en samtidig skrivning mellem vores læsning og vores UPDATE
            observer.onError(error(Status.ABORTED, "Data blev ændret samtidig af en anden. Genindlæs"));
        } catch (DataIntegrityViolationException e) {
            // En CHECK-constraint i databasen sagde nej. Bør aldrig ske, hvis Java-reglerne virker
            observer.onError(error(Status.FAILED_PRECONDITION, "Databasen afviste ændringen"));
        } catch (StatusRuntimeException e) {
            observer.onError(e);
        } catch (RuntimeException e) {
            log.error("Uventet fejl", e);
            observer.onError(error(Status.INTERNAL, "Uventet fejl i domæneserveren"));
        }
    }

    static StatusRuntimeException error(Status status, String message) {
        return status.withDescription(message).asRuntimeException();
    }

    static UUID parseId(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw error(Status.INVALID_ARGUMENT, "Ugyldigt id: " + id);
        }
    }

    static OffsetDateTime parseTime(String text) {
        try {
            return OffsetDateTime.parse(text);
        } catch (DateTimeParseException e) {
            throw error(Status.INVALID_ARGUMENT, "Ugyldigt tidspunkt: " + text);
        }
    }
}
