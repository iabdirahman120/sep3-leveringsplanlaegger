using Delivery.Contracts;
using Microsoft.AspNetCore.SignalR;

namespace Delivery.Bff.Live;

// Skubber en ændret ordre ud til alle forbundne disponenter. Kaldes af
// endpoints, efter Java har svaret OK på en skrivning, så der aldrig skubbes
// noget, der ikke er gemt. Alle skrivninger går gennem denne ene app-server,
// derfor ser den hver ændring uden en beskedkø eller en strøm fra Java.
public class OrderNotifier(IHubContext<OrderHub> hub)
{
    public Task OrderChanged(OrderDto order) =>
        hub.Clients.Group(OrderHub.Disponents).SendAsync("OrderChanged", order);
}
