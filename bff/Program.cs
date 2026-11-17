using Delivery.Bff;
using Delivery.Bff.Auth;
using Delivery.Bff.Dashboard;
using Delivery.Bff.Drivers;
using Delivery.Bff.Orders;
using Delivery.V1;

var builder = WebApplication.CreateBuilder(args);

// gRPC-klienter mod Java-domæneserveren. Adressen står i appsettings.json
// og overskrives i docker-compose med DomainServer__Address.
var domainServer = new Uri(builder.Configuration["DomainServer:Address"]!);
builder.Services.AddGrpcClient<AuthService.AuthServiceClient>(options => options.Address = domainServer);
builder.Services.AddGrpcClient<OrderService.OrderServiceClient>(options => options.Address = domainServer);
builder.Services.AddGrpcClient<UserService.UserServiceClient>(options => options.Address = domainServer);

builder.Services.AddExceptionHandler<GrpcErrorHandler>();
builder.Services.AddProblemDetails();

var app = builder.Build();

app.UseExceptionHandler();

// App-serveren hoster Blazor-klienten, så browseren kun taler med én adresse.
// Derfor kan session-cookien være SameSite=Strict.
if (app.Environment.IsDevelopment())
{
    app.UseWebAssemblyDebugging();
}
app.UseBlazorFrameworkFiles();
// Browseren skal spørge efter ny index.html og CSS hver gang. Ellers peger en
// gammel index.html på Blazor-filer, der ikke findes længere efter et nyt build.
var noCache = new StaticFileOptions
{
    OnPrepareResponse = ctx =>
    {
        if (ctx.File.Name.EndsWith(".css") || ctx.File.Name == "index.html")
        {
            ctx.Context.Response.Headers.CacheControl = "no-cache";
        }
    },
};
app.UseStaticFiles(noCache);

app.MapAuthEndpoints();
app.MapOrderEndpoints();
app.MapDriverEndpoints();
app.MapDashboardEndpoints();
app.MapFallbackToFile("index.html", noCache);

app.Run();
