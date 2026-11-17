namespace Delivery.Contracts;

// F9: de tre tal disponenten skal bruge. Regnes ud af app-serveren.
public record DashboardDto(int Unassigned, int Late, IReadOnlyList<DriverLoadDto> LoadPerDriver);

public record DriverLoadDto(string DriverId, string DriverName, string WarehouseId, bool Active, int ActiveOrders);
