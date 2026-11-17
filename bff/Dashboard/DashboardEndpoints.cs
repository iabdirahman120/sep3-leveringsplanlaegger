using Delivery.Bff.Auth;
using Delivery.Contracts;
using Delivery.V1;

namespace Delivery.Bff.Dashboard;

// F9. Dashboard-tallene regnes ud her i C#, ud fra de samme to gRPC-kald som
// resten af klienten bruger. Det er læsning og optælling, ingen regel der
// afgør en skrivning, så det må gerne ligge i app-serveren (projektbeskrivelsen
// afsnit 6: "aggregering af dashboard-tal"). Java afgør stadig adgangen:
// en chauffør får 403 på ListDrivers og dermed på hele dashboardet.
public static class DashboardEndpoints
{
    private static readonly OrderStatus[] Open =
        [OrderStatus.Pending, OrderStatus.Assigned, OrderStatus.PickedUp, OrderStatus.InTransit, OrderStatus.Failed];

    private static readonly OrderStatus[] OnTheDriver =
        [OrderStatus.Assigned, OrderStatus.PickedUp, OrderStatus.InTransit];

    public static void MapDashboardEndpoints(this WebApplication app)
    {
        app.MapGet("/api/dashboard", async (HttpContext http, OrderService.OrderServiceClient orders,
            UserService.UserServiceClient users) =>
        {
            var headers = http.ToGrpcHeaders();
            var drivers = (await users.ListDriversAsync(new ListDriversRequest(), headers)).Drivers;
            var list = (await orders.ListOrdersAsync(new ListOrdersRequest(), headers)).Orders;
            var now = DateTimeOffset.UtcNow;

            // Utildelte: venter på en chauffør.
            var unassigned = list.Count(o => o.Status == OrderStatus.Pending);
            // Forsinkede: vinduet er slut, og ordren er hverken leveret eller annulleret.
            var late = list.Count(o => Open.Contains(o.Status) && DateTimeOffset.Parse(o.DeliveryWindowEnd) < now);
            // Belastning: ordrer, chaufføren har ansvaret for lige nu.
            var load = drivers
                .Select(d => new DriverLoadDto(d.Id, d.DisplayName, d.WarehouseId, d.IsActive,
                    list.Count(o => o.AssignedDriverId == d.Id && OnTheDriver.Contains(o.Status))))
                .ToList();

            return Results.Ok(new DashboardDto(unassigned, late, load));
        });
    }
}
