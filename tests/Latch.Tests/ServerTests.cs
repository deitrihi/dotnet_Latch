// 서버 통합 테스트: 페어링, 디바이스 토큰 인증, 정책 push, 연결 보고
using System.Net;
using System.Net.Http.Json;
using System.Security.Claims;
using Latch.Server.Data;
using Latch.Server.Services;
using Latch.Shared;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.SignalR.Client;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Options;

namespace Latch.Tests;

public sealed class ServerTests : IDisposable
{
    private readonly string _dataDir = Path.Combine(Path.GetTempPath(), "latch-test-" + Guid.NewGuid());
    private readonly WebApplicationFactory<Program> _factory;

    private string PackagePath => Path.Combine(_dataDir, "pkg.zip");

    public ServerTests()
    {
        _factory = new WebApplicationFactory<Program>()
            .WithWebHostBuilder(b => b
                .UseSetting("Latch:DataDir", _dataDir)
                .UseSetting("Latch:AgentPackagePath", Path.Combine(_dataDir, "pkg.zip")));
    }

    /// <summary>DB에 계정을 직접 삽입. 레이트리밋 소진 없이 계정을 준비할 때 사용.</summary>
    private async Task<int> SeedAccountAsync(string username, string password = "test-pass-123", int level = 1)
    {
        using var scope = _factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<LatchDb>();
        var hasher = scope.ServiceProvider.GetRequiredService<IPasswordHasher<AdminAccount>>();
        var account = new AdminAccount { Username = username, Level = level };
        account.PasswordHash = hasher.HashPassword(account, password);
        db.Admins.Add(account);
        await db.SaveChangesAsync();
        return account.Id;
    }

    /// <summary>계정이 이미 있을 때 HTTP 로그인만 수행.</summary>
    private async Task<HttpClient> LoginOnlyAsync(string username, string password = "test-pass-123")
    {
        var client = _factory.CreateClient();
        var html = await client.GetStringAsync("/Login");
        var token = ExtractAntiforgery(html);
        (await client.PostAsync("/Login", new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["__RequestVerificationToken"] = token,
            ["Username"] = username,
            ["Password"] = password,
        }))).EnsureSuccessStatusCode();
        return client;
    }

    /// <summary>HTTP로 계정 등록 → 로그인까지 완전한 흐름 (가입 엔드포인트 검증용).</summary>
    private async Task<HttpClient> RegisterAndLoginAsync(string username = "parent", string password = "test-pass-123")
    {
        var client = _factory.CreateClient();

        var regHtml = await client.GetStringAsync("/Register");
        (await client.PostAsync("/Register", new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["__RequestVerificationToken"] = ExtractAntiforgery(regHtml),
            ["Username"] = username,
            ["Password"] = password,
            ["Confirm"] = password,
        }))).EnsureSuccessStatusCode();

        var loginHtml = await client.GetStringAsync("/Login");
        (await client.PostAsync("/Login", new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["__RequestVerificationToken"] = ExtractAntiforgery(loginHtml),
            ["Username"] = username,
            ["Password"] = password,
        }))).EnsureSuccessStatusCode();

        return client;
    }

    private static string ExtractAntiforgery(string html) =>
        System.Text.RegularExpressions.Regex
            .Match(html, "name=\"__RequestVerificationToken\" type=\"hidden\" value=\"([^\"]+)\"")
            .Groups[1].Value;

    public void Dispose()
    {
        _factory.Dispose();
        Microsoft.Data.Sqlite.SqliteConnection.ClearAllPools();
        try { Directory.Delete(_dataDir, true); } catch (IOException) { }
    }

    private async Task<PairResponse> PairAsync(int accountId, string? platform = null)
    {
        string code;
        using (var scope = _factory.Services.CreateScope())
            code = (await scope.ServiceProvider.GetRequiredService<DeviceService>().CreatePairingCodeAsync(accountId)).Code;

        var res = await _factory.CreateClient().PostAsJsonAsync(AgentHub.PairPath, new PairRequest(code, "KID-PC", platform));
        res.EnsureSuccessStatusCode();
        return (await res.Content.ReadFromJsonAsync<PairResponse>())!;
    }

    private HubConnection CreateHub(string token) =>
        new HubConnectionBuilder()
            .WithUrl(new Uri(_factory.Server.BaseAddress, AgentHub.Path), o =>
            {
                o.HttpMessageHandlerFactory = _ => _factory.Server.CreateHandler();
                o.Transports = Microsoft.AspNetCore.Http.Connections.HttpTransportType.LongPolling;
                o.AccessTokenProvider = () => Task.FromResult<string?>(token);
            })
            .Build();

    [Fact]
    public async Task Pair_WithUnknownCode_IsRejected()
    {
        var res = await _factory.CreateClient().PostAsJsonAsync(AgentHub.PairPath, new PairRequest("NOPE1234", "x"));
        Assert.Equal(HttpStatusCode.BadRequest, res.StatusCode);
    }

    [Fact]
    public async Task AndroidDevice_AcceptsPackageNamesAndDropsExe()
    {
        var accountId = await SeedAccountAsync("parent");
        var pair = await PairAsync(accountId, DevicePlatform.Android);
        var client = await LoginOnlyAsync("parent");

        var html = await client.GetStringAsync($"/Device/{pair.DeviceId}");
        Assert.Contains("com.discord", html); // 안드로이드용 예시 문구
        var res = await client.PostAsync($"/Device/{pair.DeviceId}?handler=Lists", new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["__RequestVerificationToken"] = ExtractAntiforgery(html),
            ["apps"] = "com.discord\nDiscord.exe",
            ["domains"] = "youtube.com",
        }));
        res.EnsureSuccessStatusCode();
        Assert.Contains("무시된 항목: Discord.exe", await res.Content.ReadAsStringAsync());

        using var scope = _factory.Services.CreateScope();
        var device = await scope.ServiceProvider.GetRequiredService<LatchDb>().Devices.FindAsync(pair.DeviceId);
        Assert.Equal(DevicePlatform.Android, device!.Platform);
        Assert.Equal("com.discord", device.BlockedApps);
    }

    [Fact]
    public async Task Pair_WithoutPlatform_DefaultsToWindows()
    {
        var accountId = await SeedAccountAsync("owner");
        var pair = await PairAsync(accountId);
        using var scope = _factory.Services.CreateScope();
        var device = await scope.ServiceProvider.GetRequiredService<LatchDb>().Devices.FindAsync(pair.DeviceId);
        Assert.Equal(DevicePlatform.Windows, device!.Platform);
    }

    [Fact]
    public async Task PairingCode_IsSingleUse()
    {
        var accountId = await SeedAccountAsync("owner");
        string code;
        using (var scope = _factory.Services.CreateScope())
            code = (await scope.ServiceProvider.GetRequiredService<DeviceService>().CreatePairingCodeAsync(accountId)).Code;

        var client = _factory.CreateClient();
        Assert.True((await client.PostAsJsonAsync(AgentHub.PairPath, new PairRequest(code, "a"))).IsSuccessStatusCode);
        Assert.Equal(HttpStatusCode.BadRequest,
            (await client.PostAsJsonAsync(AgentHub.PairPath, new PairRequest(code, "b"))).StatusCode);
    }

    [Fact]
    public async Task Privacy_IsPublicWithoutLogin()
    {
        var client = _factory.CreateClient(new() { AllowAutoRedirect = false });
        var res = await client.GetAsync("/Privacy");
        Assert.Equal(HttpStatusCode.OK, res.StatusCode);
        Assert.Contains("개인정보처리방침", await res.Content.ReadAsStringAsync());
    }

    [Fact]
    public async Task Hub_RejectsUnknownToken()
    {
        await using var hub = CreateHub("bogus");
        await Assert.ThrowsAnyAsync<Exception>(() => hub.StartAsync());
    }

    [Fact]
    public async Task Hub_PushesPolicyAndStoresSnapshot()
    {
        var accountId = await SeedAccountAsync("owner");
        var pair = await PairAsync(accountId);
        await using var hub = CreateHub(pair.Token);
        var pushed = new TaskCompletionSource<DevicePolicy>(TaskCreationOptions.RunContinuationsAsynchronously);
        hub.On<DevicePolicy>(AgentHub.ApplyPolicy, p => pushed.TrySetResult(p));
        await hub.StartAsync();

        var initial = await hub.InvokeAsync<DevicePolicy>(AgentHub.GetPolicy);
        Assert.False(initial.Locked);

        using (var scope = _factory.Services.CreateScope())
        {
            var svc = scope.ServiceProvider.GetRequiredService<DeviceService>();
            await svc.UpdatePolicyAsync(pair.DeviceId, accountId, d => { d.Locked = true; d.BlockedDomains = "youtube.com"; });
        }

        var policy = await pushed.Task.WaitAsync(TimeSpan.FromSeconds(10));
        Assert.True(policy.Locked);
        Assert.Equal(["youtube.com"], policy.BlockedDomains);
        Assert.Equal(initial.Version + 1, policy.Version);

        var snapshot = new ConnectionSnapshot(DateTimeOffset.UtcNow,
            [new ConnectionInfo(42, "chrome", "10.0.0.2:5000", "142.250.0.1", 443, "Established")]);
        await hub.InvokeAsync(AgentHub.ReportConnections, snapshot);

        using (var scope = _factory.Services.CreateScope())
        {
            var device = await scope.ServiceProvider.GetRequiredService<LatchDb>().Devices.FindAsync(pair.DeviceId);
            Assert.Equal("chrome", DeviceService.ReadSnapshot(device!)!.Connections.Single().ProcessName);
            Assert.True(_factory.Services.GetRequiredService<ConnectionTracker>().IsOnline(pair.DeviceId));
        }
    }

    [Fact]
    public async Task AgentDownload_RequiresLogin()
    {
        var client = _factory.CreateClient(new WebApplicationFactoryClientOptions { AllowAutoRedirect = false });
        var res = await client.GetAsync(AgentPackage.DownloadPath);
        Assert.Equal(HttpStatusCode.Redirect, res.StatusCode);
        Assert.StartsWith("/Login", res.Headers.Location!.PathAndQuery);
    }

    [Fact]
    public async Task AgentDownload_ServesPackageAfterLogin()
    {
        // HTTP 가입·로그인 흐름 전체 검증
        var client = await RegisterAndLoginAsync();
        Assert.Equal(HttpStatusCode.NotFound, (await client.GetAsync(AgentPackage.DownloadPath)).StatusCode);
        Assert.Contains("설치 패키지가 없습니다", await client.GetStringAsync("/"));

        Directory.CreateDirectory(_dataDir);
        await File.WriteAllBytesAsync(PackagePath, [0x50, 0x4B, 0x05, 0x06]);

        var res = await client.GetAsync(AgentPackage.DownloadPath);
        res.EnsureSuccessStatusCode();
        Assert.Equal("application/zip", res.Content.Headers.ContentType!.MediaType);
        Assert.Equal(AgentPackage.FileName, res.Content.Headers.ContentDisposition!.FileNameStar);
        Assert.Equal(4, (await res.Content.ReadAsByteArrayAsync()).Length);
        Assert.Contains("설치 파일 받기", await client.GetStringAsync("/"));
    }

    [Fact]
    public async Task IndexLockButton_TogglesLock()
    {
        var accountId = await SeedAccountAsync("parent");
        var pair = await PairAsync(accountId);
        var client = await LoginOnlyAsync("parent");

        for (var expected = true; ; expected = !expected)
        {
            var html = await client.GetStringAsync("/");
            var form = System.Text.RegularExpressions.Regex.Match(html,
                "<form method=\"post\" action=\"([^\"]*handler=Lock[^\"]*)\">(.*?)</form>",
                System.Text.RegularExpressions.RegexOptions.Singleline);
            Assert.True(form.Success, "목록 화면에 잠금 폼이 없음");

            var fields = System.Text.RegularExpressions.Regex
                .Matches(form.Groups[2].Value, "name=\"([^\"]+)\"[^>]*value=\"([^\"]*)\"")
                .ToDictionary(m => m.Groups[1].Value, m => System.Net.WebUtility.HtmlDecode(m.Groups[2].Value));
            var res = await client.PostAsync(System.Net.WebUtility.HtmlDecode(form.Groups[1].Value),
                new FormUrlEncodedContent(fields));
            res.EnsureSuccessStatusCode();

            using var scope = _factory.Services.CreateScope();
            var device = await scope.ServiceProvider.GetRequiredService<LatchDb>().Devices.FindAsync(pair.DeviceId);
            Assert.Equal(expected, device!.Locked);
            if (!expected) break;
        }
    }

    [Fact]
    public async Task Index_FiltersDevicesByAccount()
    {
        var aliceId = await SeedAccountAsync("alice");
        var alicePair = await PairAsync(aliceId);

        // bob 계정으로 로그인해도 alice 디바이스가 보이지 않아야 한다
        await SeedAccountAsync("bob");
        var bobClient = await LoginOnlyAsync("bob");
        var html = await bobClient.GetStringAsync("/");
        Assert.DoesNotContain(alicePair.DeviceId.ToString(), html);
    }

    [Fact]
    public async Task Device_OtherAccountCannotAccess()
    {
        var aliceId = await SeedAccountAsync("alice");
        var pair = await PairAsync(aliceId);

        await SeedAccountAsync("bob");
        var bobClient = await LoginOnlyAsync("bob");
        var res = await bobClient.GetAsync($"/Device/{pair.DeviceId}");
        Assert.Equal(HttpStatusCode.NotFound, res.StatusCode);
    }

    [Fact]
    public async Task Admin_Level0_CanAccessOtherAccountDevice()
    {
        var aliceId = await SeedAccountAsync("alice");
        var pair = await PairAsync(aliceId);

        await SeedAccountAsync("admin-user", level: 0);
        var adminClient = await LoginOnlyAsync("admin-user");
        var res = await adminClient.GetAsync($"/Device/{pair.DeviceId}");
        Assert.Equal(HttpStatusCode.OK, res.StatusCode);
    }

    [Fact]
    public async Task WebPages_RequireLogin()
    {
        var client = _factory.CreateClient(new WebApplicationFactoryClientOptions { AllowAutoRedirect = false });
        var res = await client.GetAsync("/");
        Assert.Equal(HttpStatusCode.Redirect, res.StatusCode);
        Assert.StartsWith("/Login", res.Headers.Location!.PathAndQuery);
    }

    [Fact]
    public async Task OldCookieWithoutAccountClaims_RedirectsToLogin()
    {
        // 다중 계정 이전에 발급된 쿠키: 계정 ID·level 클레임이 없음 → 500 대신 재로그인
        var pair = await PairAsync(await SeedAccountAsync("parent"));
        var options = _factory.Services.GetRequiredService<IOptionsMonitor<CookieAuthenticationOptions>>()
            .Get(CookieAuthenticationDefaults.AuthenticationScheme);
        var identity = new ClaimsIdentity([new Claim(ClaimTypes.Name, "admin")], CookieAuthenticationDefaults.AuthenticationScheme);
        var ticket = new AuthenticationTicket(new ClaimsPrincipal(identity), CookieAuthenticationDefaults.AuthenticationScheme);
        var cookie = options.TicketDataFormat.Protect(ticket);

        var client = _factory.CreateClient(new WebApplicationFactoryClientOptions { AllowAutoRedirect = false });
        foreach (var path in new[] { "/", $"/Device/{pair.DeviceId}" })
        {
            var req = new HttpRequestMessage(HttpMethod.Get, path);
            req.Headers.Add("Cookie", $"{options.Cookie.Name}={cookie}");
            var res = await client.SendAsync(req);

            Assert.Equal(HttpStatusCode.Redirect, res.StatusCode);
            Assert.StartsWith("/Login", res.Headers.Location!.PathAndQuery);
        }
    }
}
