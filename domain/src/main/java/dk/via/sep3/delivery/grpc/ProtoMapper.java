package dk.via.sep3.delivery.grpc;

import dk.via.sep3.delivery.order.DeliveryOrder;
import dk.via.sep3.delivery.order.OrderEventEntity;
import dk.via.sep3.delivery.order.OrderLine;
import dk.via.sep3.delivery.order.Status;
import dk.via.sep3.delivery.stock.StockItem;
import dk.via.sep3.delivery.user.UserAccount;

/** Oversætter mellem JPA-entiteter og de genererede gRPC-beskeder. Ingen regler. */
final class ProtoMapper {

    private ProtoMapper() {
    }

    static Order toProto(DeliveryOrder o) {
        Order.Builder b = Order.newBuilder()
                .setId(o.getId().toString())
                .setStatus(toProto(o.getStatus()))
                .setWarehouseId(o.getWarehouseId())
                .setCustomerName(o.getCustomerName())
                .setAddress(o.getAddress())
                .setDeliveryWindowStart(o.getDeliveryWindowStart().toString())
                .setDeliveryWindowEnd(o.getDeliveryWindowEnd().toString())
                .setCreatedAt(o.getCreatedAt().toString())
                .setReceivedBy(o.getReceivedBy() == null ? "" : o.getReceivedBy())
                .setVersion(o.getVersion());
        if (o.getAssignedDriver() != null) {
            b.setAssignedDriverId(o.getAssignedDriver().getId().toString())
                    .setAssignedDriverName(o.getAssignedDriver().getDisplayName());
        }
        for (OrderLine line : o.getLines()) {
            b.addItems(OrderItem.newBuilder()
                    .setProductId(line.getProductId())
                    .setProductName(line.getProductName())
                    .setQuantity(line.getQuantity()));
        }
        return b.build();
    }

    static OrderEvent toProto(OrderEventEntity e) {
        return OrderEvent.newBuilder()
                .setId(e.getId().toString())
                .setOrderId(e.getOrderId().toString())
                .setActorId(e.getActorId().toString())
                .setActorDisplayName(e.getActorName())
                .setFromStatus(e.getFromStatus() == null ? OrderStatus.ORDER_STATUS_UNSPECIFIED : toProto(e.getFromStatus()))
                .setToStatus(toProto(e.getToStatus()))
                .setNote(e.getNote() == null ? "" : e.getNote())
                .setOccurredAt(e.getOccurredAt().toString())
                .build();
    }

    static User toProto(UserAccount u) {
        return User.newBuilder()
                .setId(u.getId().toString())
                .setUsername(u.getUsername())
                .setDisplayName(u.getDisplayName())
                .setRole(u.getRole() == dk.via.sep3.delivery.user.Role.DISPONENT ? Role.ROLE_DISPONENT : Role.ROLE_CHAUFFOER)
                .setWarehouseId(u.getWarehouseId() == null ? "" : u.getWarehouseId())
                .setIsActive(u.isActive())
                .build();
    }

    static StockLine toProto(StockItem s) {
        return StockLine.newBuilder()
                .setWarehouseId(s.getWarehouseId())
                .setProductId(s.getProductId())
                .setProductName(s.getProductName())
                .setQuantity(s.getQuantity())
                .build();
    }

    static OrderStatus toProto(Status s) {
        return OrderStatus.valueOf("ORDER_STATUS_" + s.name());
    }

    static Status fromProto(OrderStatus s) {
        if (s == OrderStatus.ORDER_STATUS_UNSPECIFIED || s == OrderStatus.UNRECOGNIZED) {
            throw GrpcCalls.error(io.grpc.Status.INVALID_ARGUMENT, "to_status mangler");
        }
        return Status.valueOf(s.name().substring("ORDER_STATUS_".length()));
    }
}
