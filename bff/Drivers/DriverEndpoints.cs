using Delivery.Bff.Auth;
using Delivery.Bff.Live;
using Delivery.Bff.Orders;
using Delivery.Contracts;
using Delivery.V1;

namespace Delivery.Bff.Drivers;

public static class DriverEndpoints
{
    public static void MapDriverEndpoints(this WebApplication app)
    {
        var drivers = app.MapGroup("/api/drivers");

        drivers.MapGet("/", async (HttpContext http, UserService.UserServiceClient grpc) =>
        {
            var response = await grpc.ListDriversAsync(new ListDriversRequest(), http.ToGrpcHeaders());
            return Results.Ok(response.Drivers.Select(OrderMapping.ToDto));
        });

        // F10. Java deaktiverer, sletter sessioner og frigiver ordrer i én transaktion.
        drivers.MapPost("/{id}/deactivate", async (string id, HttpContext http, UserService.UserServiceClient grpc,
            OrderService.OrderServiceClient orders, OrderNotifier live) =>
        {
            var headers = http.ToGrpcHeaders();
            var response = await grpc.DeactivateDriverAsync(new DeactivateDriverRequest { DriverId = id }, headers);
            // De frigivne ordrer er ændret (tilbage til Afventer). Hent dem og skub dem ud.
            foreach (var orderId in response.ReleasedOrderIds)
            {
                var released = await orders.GetOrderAsync(new GetOrderRequest { OrderId = orderId }, headers);
                await live.OrderChanged(OrderMapping.ToDto(released.Order));
            }
            return Results.Ok(new DeactivationDto(response.SessionsDeleted, response.ReleasedOrderIds.ToList()));
        });
    }
}
