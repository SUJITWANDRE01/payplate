FROM mcr.microsoft.com/dotnet/sdk:8.0 AS build
WORKDIR /src
COPY BillingService.csproj .
RUN dotnet restore BillingService.csproj
COPY . .
RUN dotnet publish BillingService.csproj -c Release -o /app/publish --no-restore

FROM mcr.microsoft.com/dotnet/aspnet:8.0
WORKDIR /app
COPY --from=build /app/publish .
ENV ASPNETCORE_URLS=http://+:5290
EXPOSE 5290
ENTRYPOINT ["dotnet", "BillingService.dll"]
