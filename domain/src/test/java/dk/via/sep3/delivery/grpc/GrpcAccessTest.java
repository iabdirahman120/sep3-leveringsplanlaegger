package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.auth.AuthService;
import dk.via.sep3.delivery.order.DeliveryOrder;
import dk.via.sep3.delivery.support.Fixtures;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.MetadataUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Kalder Java præcis som C# gør: over gRPC med x-session-id i metadata.
 * Beviser at ejerskab og sessionstjek virker, selvom brugerfladen omgås (I4, I5).
 */
@SpringBootTest
@Import(Fixtures.Config.class)
class GrpcAccessTest {

    @Autowired AuthInterceptor interceptor;
    @Autowired AuthGrpcService authGrpc;
    @Autowired OrderGrpcService orderGrpc;
    @Autowired UserGrpcService userGrpc;
    @Autowired AuthService auth;
    @Autowired Fixtures data;

    private Server server;
    private ManagedChannel channel;

    @BeforeEach
    void setUp() throws Exception {
        data.reset();
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor()
                .addService(authGrpc).addService(orderGrpc).addService(userGrpc)
                .intercept(interceptor)
                .build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    private OrderServiceGrpc.OrderServiceBlockingStub ordersAs(String token) {
        Metadata headers = new Metadata();
        headers.put(AuthInterceptor.SESSION_HEADER, token);
        return OrderServiceGrpc.newBlockingStub(channel).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
    }

    private String loginAs(String username) {
        return AuthServiceGrpc.newBlockingStub(channel)
                .login(LoginRequest.newBuilder().setUsername(username).setPassword(Fixtures.PASSWORD).build())
                .getSessionId();
    }

    @Test
    void callWithoutSessionIsUnauthenticated() {
        StatusRuntimeException e = assertThrows(StatusRuntimeException.class, () ->
                OrderServiceGrpc.newBlockingStub(channel).listOrders(ListOrdersRequest.getDefaultInstance()));
        assertEquals(Status.Code.UNAUTHENTICATED, e.getStatus().getCode());
    }

    @Test
    void driverGetsPermissionDeniedOnAnotherDriversOrder() {
        DeliveryOrder alis = data.orderAssignedToAli();
        String jonas = loginAs("jonas");

        StatusRuntimeException read = assertThrows(StatusRuntimeException.class, () ->
                ordersAs(jonas).getOrder(GetOrderRequest.newBuilder().setOrderId(alis.getId().toString()).build()));
        assertEquals(Status.Code.PERMISSION_DENIED, read.getStatus().getCode());

        StatusRuntimeException write = assertThrows(StatusRuntimeException.class, () ->
                ordersAs(jonas).transitionOrder(TransitionOrderRequest.newBuilder()
                        .setOrderId(alis.getId().toString())
                        .setToStatus(OrderStatus.ORDER_STATUS_PICKED_UP)
                        .setExpectedVersion(alis.getVersion())
                        .build()));
        assertEquals(Status.Code.PERMISSION_DENIED, write.getStatus().getCode());

        assertEquals(1, ordersAs(loginAs("ali")).listOrders(ListOrdersRequest.getDefaultInstance()).getOrdersCount());
    }

    @Test
    void staleVersionIsAborted() {
        DeliveryOrder order = data.orderAssignedToAli();
        String ali = loginAs("ali");
        TransitionOrderRequest pickUp = TransitionOrderRequest.newBuilder()
                .setOrderId(order.getId().toString())
                .setToStatus(OrderStatus.ORDER_STATUS_PICKED_UP)
                .setExpectedVersion(order.getVersion())
                .build();

        ordersAs(ali).transitionOrder(pickUp);
        StatusRuntimeException e = assertThrows(StatusRuntimeException.class, () -> ordersAs(ali).transitionOrder(pickUp));
        assertEquals(Status.Code.ABORTED, e.getStatus().getCode());
    }

    @Test
    void deactivatedDriversNextCallIsUnauthenticated() {
        String ali = loginAs("ali");
        ordersAs(ali).listOrders(ListOrdersRequest.getDefaultInstance());

        Metadata headers = new Metadata();
        headers.put(AuthInterceptor.SESSION_HEADER, loginAs("disponent"));
        UserServiceGrpc.newBlockingStub(channel).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                .deactivateDriver(DeactivateDriverRequest.newBuilder().setDriverId(data.ali.getId().toString()).build());

        StatusRuntimeException e = assertThrows(StatusRuntimeException.class, () ->
                ordersAs(ali).listOrders(ListOrdersRequest.getDefaultInstance()));
        assertEquals(Status.Code.UNAUTHENTICATED, e.getStatus().getCode());
    }
}
