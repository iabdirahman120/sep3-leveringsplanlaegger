package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.auth.Actor;
import dk.via.sep3.delivery.order.DeliveryOrder;
import dk.via.sep3.delivery.order.NewOrder;
import dk.via.sep3.delivery.order.OrderService;
import dk.via.sep3.delivery.order.Status;
import dk.via.sep3.delivery.stock.StockService;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static dk.via.sep3.delivery.grpc.GrpcCalls.parseId;
import static dk.via.sep3.delivery.grpc.GrpcCalls.parseTime;
import static dk.via.sep3.delivery.grpc.GrpcCalls.respond;

/**
 * Oversætter mellem gRPC-beskederne fra proto/delivery.proto og domænet.
 * Ingen forretningsregler her, kun mapning. Hvem der kalder, kommer fra
 * AuthInterceptor, aldrig fra beskeden.
 */
@Component
public class OrderGrpcService extends OrderServiceGrpc.OrderServiceImplBase {

    private final OrderService orders;
    private final StockService stock;

    public OrderGrpcService(OrderService orders, StockService stock) {
        this.orders = orders;
        this.stock = stock;
    }

    @Override
    public void listOrders(ListOrdersRequest request, StreamObserver<ListOrdersResponse> observer) {
        respond(observer, () -> {
            ListOrdersResponse.Builder response = ListOrdersResponse.newBuilder();
            Set<Status> statuses = request.getStatusesList().stream()
                    .map(ProtoMapper::fromProto)
                    .collect(Collectors.toSet());
            orders.listOrders(actor(), statuses, request.getWarehouseId())
                    .forEach(o -> response.addOrders(ProtoMapper.toProto(o)));
            return response.build();
        });
    }

    @Override
    public void getOrder(GetOrderRequest request, StreamObserver<GetOrderResponse> observer) {
        respond(observer, () -> {
            UUID id = parseId(request.getOrderId());
            GetOrderResponse.Builder response = GetOrderResponse.newBuilder()
                    .setOrder(ProtoMapper.toProto(orders.getOrder(actor(), id)));
            orders.timeline(actor(), id).forEach(e -> response.addTimeline(ProtoMapper.toProto(e)));
            return response.build();
        });
    }

    @Override
    public void getAllowedTransitions(GetAllowedTransitionsRequest request,
                                      StreamObserver<GetAllowedTransitionsResponse> observer) {
        respond(observer, () -> {
            Set<Status> allowed = orders.allowedTransitions(actor(), parseId(request.getOrderId()));
            GetAllowedTransitionsResponse.Builder response = GetAllowedTransitionsResponse.newBuilder()
                    .setRequiresDeliveryProof(allowed.contains(Status.DELIVERED));
            allowed.forEach(s -> response.addAllowed(ProtoMapper.toProto(s)));
            return response.build();
        });
    }

    @Override
    public void transitionOrder(TransitionOrderRequest request, StreamObserver<Order> observer) {
        respond(observer, () -> {
            DeliveryOrder updated = orders.transition(actor(), parseId(request.getOrderId()),
                    ProtoMapper.fromProto(request.getToStatus()), request.getExpectedVersion(), request.getReceivedBy());
            return ProtoMapper.toProto(updated);
        });
    }

    @Override
    public void createOrder(CreateOrderRequest request, StreamObserver<Order> observer) {
        respond(observer, () -> {
            NewOrder input = new NewOrder(request.getWarehouseId(), request.getCustomerName(), request.getAddress(),
                    request.getItemsList().stream()
                            .map(i -> new NewOrder.Line(i.getProductId(), i.getQuantity()))
                            .toList(),
                    parseTime(request.getDeliveryWindowStart()), parseTime(request.getDeliveryWindowEnd()));
            return ProtoMapper.toProto(orders.createOrder(actor(), input));
        });
    }

    @Override
    public void assignDriver(AssignDriverRequest request, StreamObserver<Order> observer) {
        respond(observer, () -> ProtoMapper.toProto(orders.assignDriver(actor(),
                parseId(request.getOrderId()), parseId(request.getDriverId()), request.getExpectedVersion())));
    }

    @Override
    public void listStock(ListStockRequest request, StreamObserver<ListStockResponse> observer) {
        respond(observer, () -> {
            ListStockResponse.Builder response = ListStockResponse.newBuilder();
            stock.listStock(actor(), request.getWarehouseId()).forEach(s -> response.addLines(ProtoMapper.toProto(s)));
            return response.build();
        });
    }

    private static Actor actor() {
        return AuthInterceptor.ACTOR.get();
    }
}
