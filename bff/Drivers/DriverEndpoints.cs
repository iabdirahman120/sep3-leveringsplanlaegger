using Delivery.Bff.Auth;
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
        drivers.MapPost("/{id}/deactivate", async (string id, HttpContext http, UserService.UserServiceClient grpc) =>
        {
            var response = await grpc.DeactivateDriverAsync(
                new DeactivateDriverRequest { DriverId = id }, http.ToGrpcHeaders());
            return Results.Ok(new DeactivationDto(response.SessionsDeleted, response.ReleasedOrderIds.ToList()));
        });
    }
}
