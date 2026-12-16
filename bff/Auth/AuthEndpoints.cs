using Delivery.Bff.Orders;
using Delivery.Contracts;
using Delivery.V1;
using Grpc.Core;

namespace Delivery.Bff.Auth;

public static class AuthEndpoints
{
    public static void MapAuthEndpoints(this WebApplication app)
    {
        var auth = app.MapGroup("/api/auth");

        // Forkert brugernavn eller kode: Java svarer UNAUTHENTICATED, som bliver til 401.
        auth.MapPost("/login", async (LoginDto body, HttpContext http, AuthService.AuthServiceClient grpc) =>
        {
            var response = await grpc.LoginAsync(new LoginRequest { Username = body.Username, Password = body.Password });
            SessionCookie.Set(http, response.SessionId, DateTimeOffset.Parse(response.ExpiresAt));
            return Results.Ok(OrderMapping.ToDto(response.User));
        });

        auth.MapPost("/logout", async (HttpContext http, AuthService.AuthServiceClient grpc) =>
        {
            try
            {
                await grpc.LogoutAsync(new LogoutRequest(), http.ToGrpcHeaders());
            }
            catch (RpcException e) when (e.StatusCode == StatusCode.Unauthenticated)
            {
                // Sessionen var allerede væk. Cookien skal slettes alligevel.
            }
            SessionCookie.Clear(http);
            return Results.NoContent();
        });

        auth.MapGet("/me", async (HttpContext http, AuthService.AuthServiceClient grpc) =>
        {
            var response = await grpc.GetCurrentUserAsync(new GetCurrentUserRequest(), http.ToGrpcHeaders());
            return Results.Ok(OrderMapping.ToDto(response.User));
        });
    }
}
