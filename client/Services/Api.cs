using System.Net;
using System.Net.Http.Json;
using Delivery.Contracts;
using Microsoft.AspNetCore.Components;

namespace Delivery.Client.Services;

// Klientens eneste vej til serveren. Session-cookien sendes automatisk af
// browseren, så her er ingen token-håndtering. Fejl fra app-serveren bliver
// til en ApiException med Javas forklaring, så siden kan vise den.
public class Api(HttpClient http, NavigationManager nav)
{
    // ---- login

    public async Task<UserDto> LoginAsync(string username, string password) =>
        await Read<UserDto>(await http.PostAsJsonAsync("api/auth/login", new LoginDto(username, password)), redirectOn401: false);

    public async Task LogoutAsync() => await http.PostAsync("api/auth/logout", null);

    // Null, hvis man ikke er logget ind. Bruges ved opstart til at vælge visning.
    public async Task<UserDto?> MeAsync()
    {
        var response = await http.GetAsync("api/auth/me");
        return response.StatusCode == HttpStatusCode.Unauthorized ? null : await Read<UserDto>(response, redirectOn401: false);
    }

    // ---- ordrer

    // F13: filtrene bliver til query-parametre, fx ?status=PENDING&warehouse=lager-aarhus
    public async Task<List<OrderDto>> GetOrdersAsync(IEnumerable<string>? statuses = null, string? warehouse = null)
    {
        var query = (statuses ?? []).Select(s => $"status={Uri.EscapeDataString(s)}").ToList();
        if (!string.IsNullOrEmpty(warehouse))
        {
            query.Add($"warehouse={Uri.EscapeDataString(warehouse)}");
        }
        var url = query.Count == 0 ? "api/orders" : "api/orders?" + string.Join("&", query);
        return await Read<List<OrderDto>>(await http.GetAsync(url));
    }

    public async Task<OrderDetailDto> GetOrderAsync(string id) =>
        await Read<OrderDetailDto>(await http.GetAsync($"api/orders/{id}"));

    public async Task<TransitionsDto> GetAllowedAsync(string id) =>
        await Read<TransitionsDto>(await http.GetAsync($"api/orders/{id}/transitions"));

    public async Task<OrderDto> TransitionAsync(string id, string toStatus, long expectedVersion, string? receivedBy = null) =>
        await Read<OrderDto>(await http.PostAsJsonAsync($"api/orders/{id}/transition",
            new TransitionRequestDto(toStatus, expectedVersion, receivedBy)));

    public async Task<OrderDto> CreateOrderAsync(CreateOrderDto order) =>
        await Read<OrderDto>(await http.PostAsJsonAsync("api/orders", order));

    public async Task<OrderDto> AssignAsync(string id, string driverId, long expectedVersion) =>
        await Read<OrderDto>(await http.PostAsJsonAsync($"api/orders/{id}/assign", new AssignDriverDto(driverId, expectedVersion)));

    public async Task<List<StockDto>> GetStockAsync() =>
        await Read<List<StockDto>>(await http.GetAsync("api/stock"));

    // ---- chauffører og dashboard

    public async Task<List<UserDto>> GetDriversAsync() =>
        await Read<List<UserDto>>(await http.GetAsync("api/drivers"));

    public async Task<DeactivationDto> DeactivateAsync(string driverId) =>
        await Read<DeactivationDto>(await http.PostAsync($"api/drivers/{driverId}/deactivate", null));

    public async Task<DashboardDto> GetDashboardAsync() =>
        await Read<DashboardDto>(await http.GetAsync("api/dashboard"));

    private async Task<T> Read<T>(HttpResponseMessage response, bool redirectOn401 = true)
    {
        if (!response.IsSuccessStatusCode)
        {
            var problem = await response.Content.ReadFromJsonAsync<ProblemDto>();
            var message = problem?.Detail ?? response.ReasonPhrase ?? "Ukendt fejl";
            // 401 betyder, at sessionen er væk: udløbet, logget ud eller deaktiveret.
            if (redirectOn401 && response.StatusCode == HttpStatusCode.Unauthorized)
            {
                nav.NavigateTo($"login?besked={Uri.EscapeDataString(message)}");
            }
            throw new ApiException((int)response.StatusCode, message);
        }
        return (await response.Content.ReadFromJsonAsync<T>())!;
    }

    private record ProblemDto(string? Detail);
}

public class ApiException(int statusCode, string message) : Exception(message)
{
    public int StatusCode { get; } = statusCode;
}
