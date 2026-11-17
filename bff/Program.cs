using Delivery.Bff;
using Delivery.Bff.Auth;
using Delivery.Bff.Dashboard;
using Delivery.Bff.Drivers;
using Delivery.Bff.Live;
using Delivery.Bff.Orders;
using Delivery.V1;

var builder = WebApplication.CreateBuilder(args);

// gRPC-klienter mod Java-domæneserveren. Adressen står i appsettings.json
// og overskrives i docker-compose med DomainServer__Address.
var domainServer = new Uri(builder.Configuration["DomainServer:Address"]!);
builder.Services.AddGrpcClient<AuthService.AuthServiceClient>(options => options.Address = domainServer);
builder.Services.AddGrpcClient<OrderService.OrderServiceClient>(options => options.Address = domainServer);
builder.Services.AddGrpcClient<UserService.UserServiceClient>(options => options.Address = domainServer);

// F12: SignalR til live-opdatering af disponentens tavle.
builder.Services.AddSignalR();
builder.Services.AddSingleton<OrderNotifier>();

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
// Klientens filer, også Blazor-filerne i _framework, serveres som "static assets":
// .NET kender hver fil og dens hash fra byggeriet, sætter ETag og cache-headers
// selv, og finder den rigtige fil, også når navnet på disken har en hash
// (fx dotnet.rpscn7mdox.js).
app.MapStaticAssets();

app.MapAuthEndpoints();
app.MapOrderEndpoints();
app.MapDriverEndpoints();
app.MapDashboardEndpoints();
app.MapHub<OrderHub>("/hubs/orders");
// Alle andre adresser (fx /chauffoer) får index.html, så Blazor selv kan vise siden.
// no-cache: browseren spørger efter ny index.html efter hvert nyt build.
app.MapFallbackToFile("index.html", new StaticFileOptions
{
    OnPrepareResponse = ctx => ctx.Context.Response.Headers.CacheControl = "no-cache",
});

app.Run();
