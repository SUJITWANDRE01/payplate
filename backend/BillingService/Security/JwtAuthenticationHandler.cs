using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using System.Text.Encodings.Web;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication;
using Microsoft.Extensions.Options;

namespace BillingService.Security;

public class JwtAuthenticationHandler : AuthenticationHandler<AuthenticationSchemeOptions>
{
    private const string DefaultDevSecret = "payplate-dev-jwt-secret-key-must-be-at-least-32-bytes";
    private readonly IConfiguration _configuration;

    public JwtAuthenticationHandler(
        IOptionsMonitor<AuthenticationSchemeOptions> options,
        ILoggerFactory logger,
        UrlEncoder encoder,
        IConfiguration configuration)
        : base(options, logger, encoder)
    {
        _configuration = configuration;
    }

    protected override Task<AuthenticateResult> HandleAuthenticateAsync()
    {
        if (!Request.Headers.TryGetValue("Authorization", out var headerValues))
        {
            return Task.FromResult(AuthenticateResult.NoResult());
        }

        string? header = headerValues.FirstOrDefault();
        if (string.IsNullOrWhiteSpace(header) || !header.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase))
        {
            return Task.FromResult(AuthenticateResult.NoResult());
        }

        string token = header.Substring("Bearer ".Length).Trim();
        string[] parts = token.Split('.');
        if (parts.Length != 3)
        {
            return Task.FromResult(AuthenticateResult.Fail("Invalid JWT format"));
        }

        string secret = Environment.GetEnvironmentVariable("JWT_SECRET")
                        ?? _configuration["Jwt:Secret"]
                        ?? DefaultDevSecret;

        byte[] keyBytes = Encoding.UTF8.GetBytes(secret);
        if (keyBytes.Length < 32)
        {
            return Task.FromResult(AuthenticateResult.Fail("JWT secret misconfigured"));
        }

        try
        {
            byte[] headerBytes = Base64UrlDecode(parts[0]);
            using JsonDocument headerDoc = JsonDocument.Parse(headerBytes);
            string? alg = headerDoc.RootElement.TryGetProperty("alg", out var algProp)
                ? algProp.GetString()
                : null;

            byte[] signingInput = Encoding.ASCII.GetBytes($"{parts[0]}.{parts[1]}");
            byte[] expectedSig = alg switch
            {
                "HS256" => HMACSHA256.HashData(keyBytes, signingInput),
                "HS384" => HMACSHA384.HashData(keyBytes, signingInput),
                "HS512" => HMACSHA512.HashData(keyBytes, signingInput),
                _ => Array.Empty<byte>()
            };
            if (expectedSig.Length == 0)
            {
                return Task.FromResult(AuthenticateResult.Fail("Unsupported JWT algorithm"));
            }

            byte[] actualSig = Base64UrlDecode(parts[2]);

            if (!CryptographicOperations.FixedTimeEquals(expectedSig, actualSig))
            {
                return Task.FromResult(AuthenticateResult.Fail("Invalid JWT signature"));
            }

            byte[] payloadBytes = Base64UrlDecode(parts[1]);
            using JsonDocument payloadDoc = JsonDocument.Parse(payloadBytes);
            JsonElement root = payloadDoc.RootElement;

            if (root.TryGetProperty("exp", out var expProp) && expProp.TryGetInt64(out long expSeconds))
            {
                if (DateTimeOffset.FromUnixTimeSeconds(expSeconds) <= DateTimeOffset.UtcNow)
                {
                    return Task.FromResult(AuthenticateResult.Fail("JWT expired"));
                }
            }

            if (!root.TryGetProperty("type", out var typeProp) || !"AUTH".Equals(typeProp.GetString(), StringComparison.Ordinal))
            {
                return Task.FromResult(AuthenticateResult.Fail("Invalid token type"));
            }

            string? username = root.TryGetProperty("sub", out var subProp) ? subProp.GetString() : null;
            string? role = root.TryGetProperty("role", out var roleProp) ? roleProp.GetString() : null;
            string? userId = root.TryGetProperty("userid", out var uidProp) ? uidProp.ToString() : null;

            if (string.IsNullOrWhiteSpace(username) || string.IsNullOrWhiteSpace(role))
            {
                return Task.FromResult(AuthenticateResult.Fail("Missing required claims"));
            }

            var claims = new List<Claim>
            {
                new(ClaimTypes.Name, username),
                new(ClaimTypes.Role, role)
            };
            if (!string.IsNullOrWhiteSpace(userId))
            {
                claims.Add(new(ClaimTypes.NameIdentifier, userId));
            }

            var identity = new ClaimsIdentity(claims, Scheme.Name);
            var principal = new ClaimsPrincipal(identity);
            var ticket = new AuthenticationTicket(principal, Scheme.Name);
            return Task.FromResult(AuthenticateResult.Success(ticket));
        }
        catch (Exception ex)
        {
            return Task.FromResult(AuthenticateResult.Fail($"JWT validation failed: {ex.Message}"));
        }
    }

    private static byte[] Base64UrlDecode(string input)
    {
        string padded = input.Replace('-', '+').Replace('_', '/');
        int mod = padded.Length % 4;
        if (mod != 0)
        {
            padded = padded.PadRight(padded.Length + (4 - mod), '=');
        }
        return Convert.FromBase64String(padded);
    }
}
