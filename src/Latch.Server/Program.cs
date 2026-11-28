// Latch 서버 진입점: DB, 인증, SignalR, Razor Pages, 리버스 프록시 설정
using System.Threading.RateLimiting;
using Latch.Server.Data;
using Latch.Server.Hubs;
using Latch.Server.Services;
using Latch.Shared;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.AspNetCore.DataProtection;
using Microsoft.AspNetCore.HttpOverrides;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.EntityFrameworkCore;

var builder = WebApplication.CreateBuilder(args);

// Docker에서는 Latch__DataDir=/data 로 NAS 볼륨을 지정
var dataDir = Path.GetFullPath(builder.Configuration["Latch:DataDir"] ?? "data");
Directory.CreateDirectory(dataDir);

builder.Services.AddDbContext<LatchDb>(o => o.UseSqlite($"Data Source={Path.Combine(dataDir, "latch.db")}"));
builder.Services.AddDataProtection().PersistKeysToFileSystem(new DirectoryInfo(Path.Combine(dataDir, "keys")));
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddSingleton<ConnectionTracker>();
builder.Services.AddScoped<DeviceService>();
builder.Services.AddSingleton<AgentPackage>();
builder.Services.AddSingleton<IPasswordHasher<AdminAccount>, PasswordHasher<AdminAccount>>();

builder.Services.AddAuthentication(CookieAuthenticationDefaults.AuthenticationScheme)
    .AddCookie(o =>
    {
        o.LoginPath = "/Login";
        o.ExpireTimeSpan = TimeSpan.FromDays(14);
        o.SlidingExpiration = true;
    })
    .AddScheme<AuthenticationSchemeOptions, DeviceAuthHandler>(DeviceAuthHandler.SchemeName, null);
builder.Services.AddAuthorization();

builder.Services.AddRazorPages(o =>
{
    o.Conventions.AuthorizeFolder("/");
    o.Conventions.AllowAnonymousToPage("/Login");
    o.Conventions.AllowAnonymousToPage("/Setup");
    o.Conventions.AllowAnonymousToPage("/Register");
});
builder.Services.AddSignalR();

// 인터넷 노출 대비: 로그인·페어링 시도 횟수 제한
builder.Services.AddRateLimiter(o =>
{
    o.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    o.AddFixedWindowLimiter("auth", l =>
    {
        l.PermitLimit = 10;
        l.Window = TimeSpan.FromMinutes(1);
        l.QueueLimit = 0;
    });
});

// Nginx Proxy Manager 뒤에서 원래 스킴(https)·클라이언트 IP 인식
builder.Services.Configure<ForwardedHeadersOptions>(o =>
{
    o.ForwardedHeaders = ForwardedHeaders.XForwardedFor | ForwardedHeaders.XForwardedProto;
    o.KnownIPNetworks.Clear();
    o.KnownProxies.Clear();
});

var app = builder.Build();

using (var scope = app.Services.CreateScope())
{
    var db = scope.ServiceProvider.GetRequiredService<LatchDb>();
    db.Database.EnsureCreated();
    // 기존 DB(EnsureCreated로 생성된)에 새 컬럼 추가. 이미 있으면 예외를 무시한다.
    ApplySchemaUpdates(db);
}

app.UseForwardedHeaders();
app.UseStaticFiles();
app.UseRateLimiter();
app.UseAuthentication();
app.UseAuthorization();

app.MapPost(AgentHub.PairPath, async (PairRequest req, DeviceService devices) =>
        await devices.PairAsync(req) is { } res ? Results.Ok(res) : Results.BadRequest("유효하지 않거나 만료된 코드입니다."))
    .RequireRateLimiting("auth");

// 자녀 PC 설치 패키지 다운로드 (부모 로그인 필요)
app.MapGet(AgentPackage.DownloadPath, (AgentPackage package) =>
        package.Info is { } file
            ? Results.File(file.FullName, "application/zip", AgentPackage.FileName)
            : Results.NotFound("설치 패키지가 없습니다. 서버를 Docker 이미지로 배포했는지 확인하세요."))
    .RequireAuthorization();

app.MapHub<DeviceHub>(AgentHub.Path);
app.MapRazorPages();

app.Run();

static void ApplySchemaUpdates(LatchDb db)
{
    // NOT NULL은 ALTER TABLE ADD COLUMN에서 SQLite 버전 호환성 문제가 있으므로 제외.
    // 새 행의 NOT NULL은 EF Core 모델이 보장하고, 기존 행은 DEFAULT로 채운다.
    foreach (var sql in new[]
    {
        "ALTER TABLE AdminAccounts ADD COLUMN Username TEXT DEFAULT 'admin'",
        "ALTER TABLE Devices ADD COLUMN AccountId INTEGER DEFAULT 1",
        "ALTER TABLE PairingCodes ADD COLUMN AccountId INTEGER DEFAULT 1",
    })
    {
        try { db.Database.ExecuteSqlRaw(sql); } catch { }
    }
}

public partial class Program;
