using Delivery.Bff.Auth;
using Delivery.V1;
using Grpc.Core;
using Microsoft.AspNetCore.SignalR;

namespace Delivery.Bff.Live;

// F12: SignalR-hubben, som disponentens browser holder en forbindelse åben til.
// Klienten sender intet herind. Den lytter kun på "OrderChanged", som
// OrderNotifier sender, når en skrivning er lykkedes.
public class OrderHub(AuthService.AuthServiceClient auth) : Hub
{
    public const string Disponents = "disponenter";

    // Kører én gang, når browseren forbinder. Cookien kom med i forbindelsens
    // første HTTP-kald, så vi spørger Java, hvem der står bag sessionen.
    // Kun disponenter kommer i gruppen. En chauffør eller en ugyldig session
    // får forbindelsen lukket.
    public override async Task OnConnectedAsync()
    {
        try
        {
            var me = await auth.GetCurrentUserAsync(new GetCurrentUserRequest(), Context.GetHttpContext()!.ToGrpcHeaders());
            if (me.User.Role != Role.Disponent)
            {
                Context.Abort();
                return;
            }
        }
        catch (RpcException)
        {
            Context.Abort();
            return;
        }
        await Groups.AddToGroupAsync(Context.ConnectionId, Disponents);
    }
}
