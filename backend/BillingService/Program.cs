using BillingService.Models;
using BillingService.Security;
using BillingService.Services;
using Microsoft.AspNetCore.Authentication;
using Microsoft.EntityFrameworkCore;
using Steeltoe.Discovery.Eureka;

var builder = WebApplication.CreateBuilder(args);

// Add services to the container
builder.Services.AddControllers();
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen();

// Register Eureka Discovery Client
builder.Services.AddEurekaDiscoveryClient();

// JWT Authentication & Authorization
builder.Services
    .AddAuthentication("Bearer")
    .AddScheme<AuthenticationSchemeOptions, JwtAuthenticationHandler>("Bearer", null);
builder.Services.AddAuthorization();

// Register DbContext
builder.Services.AddDbContext<BillingDbContext>(options =>
    options.UseMySql(
        builder.Configuration.GetConnectionString("BillingDb"),
        new MySqlServerVersion(new Version(9, 5, 0))
    )
);

// Register Services
builder.Services.AddScoped<DiscountService>();
builder.Services.AddScoped<BillingServiceLogic>();
builder.Services.AddScoped<FeedbackService>();

var app = builder.Build();

// Configure the HTTP request pipeline
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI();
}

app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();

app.Run();
