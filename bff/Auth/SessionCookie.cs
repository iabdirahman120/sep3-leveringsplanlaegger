using Grpc.Core;

namespace Delivery.Bff.Auth;

// Browseren får session-id'et i en cookie. Den sendes automatisk med på hvert
// kald til samme adresse, så Blazor-koden aldrig selv rører ved tokenet.
// C# slår ikke sessionen op: id'et sendes videre til Java, som afgør alt.
public static class SessionCookie
{
    public const string Name = "sid";

    // Metadata svarer til HTTP-headers i gRPC. Java læser "x-session-id".
    public static Metadata ToGrpcHeaders(this HttpContext http) =>
        new() { { "x-session-id", http.Request.Cookies[Name] ?? "" } };

    public static void Set(HttpContext http, string sessionId, DateTimeOffset expires) =>
        http.Response.Cookies.Append(Name, sessionId, new CookieOptions
        {
            // HttpOnly: JavaScript kan ikke læse cookien, så et XSS-angreb kan ikke stjæle den.
            HttpOnly = true,
            // Strict: browseren sender den ikke med fra andre sider, det stopper CSRF.
            SameSite = SameSiteMode.Strict,
            Secure = http.Request.IsHttps,
            Expires = expires,
            Path = "/",
        });

    public static void Clear(HttpContext http) =>
        http.Response.Cookies.Delete(Name, new CookieOptions { Path = "/" });
}
