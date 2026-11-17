package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.auth.AuthService;
import dk.via.sep3.delivery.error.NotAuthenticatedException;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import org.springframework.stereotype.Component;

/**
 * Kører før hvert eneste gRPC-kald, undtagen Login. Læser session-id fra
 * metadata, slår sessionen op i databasen og lægger den fundne bruger i
 * gRPC-konteksten, hvor servicemetoderne henter den med ACTOR.get().
 * Fordi tjekket ligger ét sted, kan en ny RPC ikke glemme det.
 */
@Component
public class AuthInterceptor implements ServerInterceptor {

    static final Metadata.Key<String> SESSION_HEADER =
            Metadata.Key.of("x-session-id", Metadata.ASCII_STRING_MARSHALLER);
    static final Context.Key<Actor> ACTOR = Context.key("actor");
    static final Context.Key<String> SESSION_TOKEN = Context.key("session-token");

    private final AuthService auth;

    public AuthInterceptor(AuthService auth) {
        this.auth = auth;
    }

    @Override
    public <Q, R> ServerCall.Listener<Q> interceptCall(ServerCall<Q, R> call, Metadata headers,
                                                       ServerCallHandler<Q, R> next) {
        if (call.getMethodDescriptor().getFullMethodName().equals(AuthServiceGrpc.getLoginMethod().getFullMethodName())) {
            return next.startCall(call, headers);
        }
        String token = headers.get(SESSION_HEADER);
        try {
            Actor actor = auth.authenticate(token);
            Context context = Context.current().withValue(ACTOR, actor).withValue(SESSION_TOKEN, token);
            return Contexts.interceptCall(context, call, headers, next);
        } catch (NotAuthenticatedException e) {
            call.close(Status.UNAUTHENTICATED.withDescription(e.getMessage()), new Metadata());
            return new ServerCall.Listener<>() {
            };
        }
    }
}
