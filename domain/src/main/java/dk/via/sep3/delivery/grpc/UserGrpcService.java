package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.user.UserService;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

import static dk.via.sep3.delivery.grpc.GrpcCalls.parseId;
import static dk.via.sep3.delivery.grpc.GrpcCalls.respond;

@Component
public class UserGrpcService extends UserServiceGrpc.UserServiceImplBase {

    private final UserService users;

    public UserGrpcService(UserService users) {
        this.users = users;
    }

    @Override
    public void listDrivers(ListDriversRequest request, StreamObserver<ListDriversResponse> observer) {
        respond(observer, () -> {
            ListDriversResponse.Builder response = ListDriversResponse.newBuilder();
            users.listDrivers(AuthInterceptor.ACTOR.get()).forEach(u -> response.addDrivers(ProtoMapper.toProto(u)));
            return response.build();
        });
    }

    @Override
    public void deactivateDriver(DeactivateDriverRequest request, StreamObserver<DeactivateDriverResponse> observer) {
        respond(observer, () -> {
            UserService.Deactivation result = users.deactivateDriver(AuthInterceptor.ACTOR.get(),
                    parseId(request.getDriverId()));
            DeactivateDriverResponse.Builder response = DeactivateDriverResponse.newBuilder()
                    .setSessionsDeleted(result.sessionsDeleted());
            result.releasedOrderIds().forEach(id -> response.addReleasedOrderIds(id.toString()));
            return response.build();
        });
    }
}
