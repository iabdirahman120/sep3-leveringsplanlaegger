namespace Delivery.Contracts;

// REST-kontrakten mellem browseren og app-serveren. Status sendes som tekst
// (fx "ASSIGNED"), så klienten ikke kender gRPC-enum'ens tal.

public record OrderLineDto(string ProductId, string ProductName, int Quantity);

public record OrderDto(
    string Id,
    string Status,
    string WarehouseId,
    string Customer,
    string Address,
    IReadOnlyList<OrderLineDto> Lines,
    string DeliveryWindowStart,
    string DeliveryWindowEnd,
    string? DriverId,
    string? DriverName,
    string? ReceivedBy,
    long Version);

// Én linje i tidslinjen. FromStatus er null, når hændelsen er oprettelsen.
public record OrderEventDto(string ActorName, string? FromStatus, string ToStatus, string? Note, string OccurredAt);

public record OrderDetailDto(OrderDto Order, IReadOnlyList<OrderEventDto> Timeline);

public record TransitionsDto(string OrderId, IReadOnlyList<string> Allowed, bool RequiresReceivedBy);

public record TransitionRequestDto(string ToStatus, long ExpectedVersion, string? ReceivedBy);

public record AssignDriverDto(string DriverId, long ExpectedVersion);

public record NewOrderLineDto(string ProductId, int Quantity);

public record CreateOrderDto(
    string WarehouseId,
    string Customer,
    string Address,
    IReadOnlyList<NewOrderLineDto> Lines,
    DateTimeOffset WindowStart,
    DateTimeOffset WindowEnd);

public record StockDto(string WarehouseId, string ProductId, string ProductName, int Quantity);
