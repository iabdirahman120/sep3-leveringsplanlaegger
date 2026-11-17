package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.auth.AuthService;
import dk.via.sep3.delivery.auth.SessionEntity;
import dk.via.sep3.delivery.error.NotAuthenticatedException;
import dk.via.sep3.delivery.user.UserRepository;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

import static dk.via.sep3.delivery.grpc.GrpcCalls.respond;

@Component
public class AuthGrpcService extends AuthServiceGrpc.AuthServiceImplBase {

    private final AuthService auth;
    private final UserRepository users;

    public AuthGrpcService(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @Override
    public void login(LoginRequest request, StreamObserver<LoginResponse> observer) {
        respond(observer, () -> {
            SessionEntity session = auth.login(request.getUsername(), request.getPassword());
            return LoginResponse.newBuilder()
                    .setSessionId(session.getToken())
                    .setUser(ProtoMapper.toProto(session.getUser()))
                    .setExpiresAt(session.getExpiresAt().toString())
                    .build();
        });
    }

    @Override
    public void logout(LogoutRequest request, StreamObserver<LogoutResponse> observer) {
        respond(observer, () -> {
            auth.logout(AuthInterceptor.SESSION_TOKEN.get());
            return LogoutResponse.getDefaultInstance();
        });
    }

    @Override
    public void getCurrentUser(GetCurrentUserRequest request, StreamObserver<GetCurrentUserResponse> observer) {
        respond(observer, () -> {
            Actor actor = AuthInterceptor.ACTOR.get();
            var user = users.findById(actor.userId())
                    .orElseThrow(() -> new NotAuthenticatedException("Brugeren findes ikke"));
            return GetCurrentUserResponse.newBuilder().setUser(ProtoMapper.toProto(user)).build();
        });
    }
}
