namespace Delivery.Contracts;

public record LoginDto(string Username, string Password);

// Role er "DISPONENT" eller "CHAUFFOER". WarehouseId er tom for en disponent.
public record UserDto(string Id, string Username, string DisplayName, string Role, string WarehouseId, bool Active);

public record DeactivationDto(int SessionsDeleted, IReadOnlyList<string> ReleasedOrderIds);
