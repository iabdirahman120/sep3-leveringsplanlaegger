using Delivery.Contracts;
using Delivery.V1;

namespace Delivery.Bff.Orders;

// Fra gRPC-beskeder til REST-DTO'er. Ingen regler, kun omformning.
public static class OrderMapping
{
    // Samme navne som i proto-filen uden præfikset ORDER_STATUS_.
    private static readonly Dictionary<OrderStatus, string> Names = new()
    {
        [OrderStatus.Pending] = "PENDING",
        [OrderStatus.Assigned] = "ASSIGNED",
        [OrderStatus.PickedUp] = "PICKED_UP",
        [OrderStatus.InTransit] = "IN_TRANSIT",
        [OrderStatus.Delivered] = "DELIVERED",
        [OrderStatus.Failed] = "FAILED",
        [OrderStatus.Cancelled] = "CANCELLED"
    };

    public static OrderDto ToDto(Order order) => new(
        order.Id,
        ToText(order.Status),
        order.WarehouseId,
        order.CustomerName,
        order.Address,
        order.Items.Select(i => new OrderLineDto(i.ProductId, i.ProductName, i.Quantity)).ToList(),
        order.DeliveryWindowStart,
        order.DeliveryWindowEnd,
        NullIfEmpty(order.AssignedDriverId),
        NullIfEmpty(order.AssignedDriverName),
        NullIfEmpty(order.ReceivedBy),
        order.Version);

    public static OrderEventDto ToDto(OrderEvent e) => new(
        e.ActorDisplayName,
        e.FromStatus == OrderStatus.Unspecified ? null : ToText(e.FromStatus),
        ToText(e.ToStatus),
        NullIfEmpty(e.Note),
        e.OccurredAt);

    public static UserDto ToDto(User user) => new(
        user.Id,
        user.Username,
        user.DisplayName,
        user.Role == Role.Disponent ? "DISPONENT" : "CHAUFFOER",
        user.WarehouseId,
        user.IsActive);

    public static StockDto ToDto(StockLine line) =>
        new(line.WarehouseId, line.ProductId, line.ProductName, line.Quantity);

    public static string ToText(OrderStatus status) =>
        Names.TryGetValue(status, out var name) ? name : "UNSPECIFIED";

    public static bool TryParse(string text, out OrderStatus status)
    {
        var match = Names.FirstOrDefault(pair => pair.Value == text.ToUpperInvariant());
        status = match.Value is null ? OrderStatus.Unspecified : match.Key;
        return match.Value is not null;
    }

    private static string? NullIfEmpty(string text) => string.IsNullOrEmpty(text) ? null : text;
}
