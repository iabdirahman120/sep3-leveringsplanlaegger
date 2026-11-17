# App-serveren (C#) med Blazor-klienten indbygget. Bygges med repo-roden som
# kontekst, fordi både client/ og proto/ skal med.

# Trin 1: byg og publicér. Klientens filer lægges i app-serverens wwwroot.
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src
COPY proto ./proto
COPY client ./client
COPY bff ./bff
RUN dotnet publish bff/Delivery.Bff.csproj -c Release -o /out

# Trin 2: kør på runtime-billedet uden SDK.
FROM mcr.microsoft.com/dotnet/aspnet:10.0
WORKDIR /app
COPY --from=build /out .
ENV ASPNETCORE_HTTP_PORTS=8080
ENTRYPOINT ["dotnet", "Delivery.Bff.dll"]
