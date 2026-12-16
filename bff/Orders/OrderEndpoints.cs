using Delivery.Bff.Auth;
using Delivery.Bff.Live;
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

        // F13: GET /api/orders?status=PENDING&status=FAILED&warehouse=lager-aarhus
        // Filtrene sendes videre til Java, som laver dem om til en JPA-forespørgsel.
        // En chauffør får kun sine egne, også med filtre. Det afgør Java, ikke C#.
        orders.MapGet("/", async (string[]? status, string? warehouse, HttpContext http,
            OrderService.OrderServiceClient grpc) =>
        {
            var request = new ListOrdersRequest { WarehouseId = warehouse ?? "" };
            foreach (var text in status ?? [])
            {
                if (!OrderMapping.TryParse(text, out var parsed))
                {
                    return Results.Problem($"Ukendt status '{text}'", statusCode: StatusCodes.Status400BadRequest);
                }
                request.Statuses.Add(parsed);
            }
            var response = await grpc.ListOrdersAsync(request, http.ToGrpcHeaders());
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
            OrderService.OrderServiceClient grpc, OrderNotifier live) =>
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
            var dto = OrderMapping.ToDto(updated);
            await live.OrderChanged(dto);
            return Results.Ok(dto);
        });

        // F2 og F3. Lagertjekket sker i Java, i samme transaktion som oprettelsen.
        orders.MapPost("/", async (CreateOrderDto body, HttpContext http, OrderService.OrderServiceClient grpc,
            OrderNotifier live) =>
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
            var created = OrderMapping.ToDto(await grpc.CreateOrderAsync(request, http.ToGrpcHeaders()));
            await live.OrderChanged(created);
            return Results.Created($"/api/orders/{created.Id}", created);
        });

        // F4. Lagerreglen tjekkes i Java.
        orders.MapPost("/{id}/assign", async (string id, AssignDriverDto body, HttpContext http,
            OrderService.OrderServiceClient grpc, OrderNotifier live) =>
        {
            var updated = await grpc.AssignDriverAsync(new AssignDriverRequest
            {
                OrderId = id,
                DriverId = body.DriverId,
                ExpectedVersion = body.ExpectedVersion
            }, http.ToGrpcHeaders());
            var dto = OrderMapping.ToDto(updated);
            await live.OrderChanged(dto);
            return Results.Ok(dto);
        });

        app.MapGet("/api/stock", async (HttpContext http, OrderService.OrderServiceClient grpc) =>
        {
            var response = await grpc.ListStockAsync(new ListStockRequest(), http.ToGrpcHeaders());
            return Results.Ok(response.Lines.Select(OrderMapping.ToDto));
        });
    }
}
