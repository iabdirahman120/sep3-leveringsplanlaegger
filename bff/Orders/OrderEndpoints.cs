using Delivery.Bff.Auth;
using Delivery.Contracts;
using Delivery.V1;

namespace Delivery.Bff.Orders;

// REST udadtil, gRPC indadtil. Ingen regler her: hvem der må hvad, og hvilke
// overgange der er lovlige, afgør Java. Hvert kald sender sessionen med.
public static class OrderEndpoints
{
    public static void MapOrderEndpoints(this WebApplication app)
    {
        var orders = app.MapGroup("/api/orders");

        // En chauffør får kun sine egne. Det filtrerer Java, ikke C#.
        orders.MapGet("/", async (HttpContext http, OrderService.OrderServiceClient grpc) =>
        {
            var response = await grpc.ListOrdersAsync(new ListOrdersRequest(), http.ToGrpcHeaders());
            return Results.Ok(response.Orders.Select(OrderMapping.ToDto));
        });

        // Ordren med tidslinje (F8).
        orders.MapGet("/{id}", async (string id, HttpContext http, OrderService.OrderServiceClient grpc) =>
        {
            var response = await grpc.GetOrderAsync(new GetOrderRequest { OrderId = id }, http.ToGrpcHeaders());
            return Results.Ok(new OrderDetailDto(
                OrderMapping.ToDto(response.Order),
                response.Timeline.Select(OrderMapping.ToDto).ToList()));
        });

        orders.MapGet("/{id}/transitions", async (string id, HttpContext http, OrderService.OrderServiceClient grpc) =>
        {
            var response = await grpc.GetAllowedTransitionsAsync(
                new GetAllowedTransitionsRequest { OrderId = id }, http.ToGrpcHeaders());
            return Results.Ok(new TransitionsDto(id,
                response.Allowed.Select(OrderMapping.ToText).ToList(), response.RequiresDeliveryProof));
        });

        orders.MapPost("/{id}/transition", async (string id, TransitionRequestDto body, HttpContext http,
            OrderService.OrderServiceClient grpc) =>
        {
            if (!OrderMapping.TryParse(body.ToStatus, out var toStatus))
            {
                return Results.Problem($"Ukendt status '{body.ToStatus}'", statusCode: StatusCodes.Status400BadRequest);
            }
            var updated = await grpc.TransitionOrderAsync(new TransitionOrderRequest
            {
                OrderId = id,
                ToStatus = toStatus,
                ExpectedVersion = body.ExpectedVersion,
                ReceivedBy = body.ReceivedBy ?? ""
            }, http.ToGrpcHeaders());
            return Results.Ok(OrderMapping.ToDto(updated));
        });

        // F2 og F3. Lagertjekket sker i Java, i samme transaktion som oprettelsen.
        orders.MapPost("/", async (CreateOrderDto body, HttpContext http, OrderService.OrderServiceClient grpc) =>
        {
            var request = new CreateOrderRequest
            {
                WarehouseId = body.WarehouseId,
                CustomerName = body.Customer,
                Address = body.Address,
                DeliveryWindowStart = body.WindowStart.ToString("o"),
                DeliveryWindowEnd = body.WindowEnd.ToString("o"),
            };
            request.Items.AddRange(body.Lines.Select(l => new OrderItem { ProductId = l.ProductId, Quantity = l.Quantity }));
            var created = await grpc.CreateOrderAsync(request, http.ToGrpcHeaders());
            return Results.Created($"/api/orders/{created.Id}", OrderMapping.ToDto(created));
        });

        // F4. Lagerreglen tjekkes i Java.
        orders.MapPost("/{id}/assign", async (string id, AssignDriverDto body, HttpContext http,
            OrderService.OrderServiceClient grpc) =>
        {
            var updated = await grpc.AssignDriverAsync(new AssignDriverRequest
            {
                OrderId = id,
                DriverId = body.DriverId,
                ExpectedVersion = body.ExpectedVersion
            }, http.ToGrpcHeaders());
            return Results.Ok(OrderMapping.ToDto(updated));
        });

        app.MapGet("/api/stock", async (HttpContext http, OrderService.OrderServiceClient grpc) =>
        {
            var response = await grpc.ListStockAsync(new ListStockRequest(), http.ToGrpcHeaders());
            return Results.Ok(response.Lines.Select(OrderMapping.ToDto));
        });
    }
}
