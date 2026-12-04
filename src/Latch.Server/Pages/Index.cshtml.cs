// 디바이스 목록과 페어링 코드 발급을 처리하는 메인 페이지 모델
using System.Security.Claims;
using Latch.Server.Data;
using Latch.Server.Services;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace Latch.Server.Pages;

public class IndexModel(DeviceService deviceService, ConnectionTracker tracker, AgentPackage package) : PageModel
{
    public FileInfo? Package => package.Info;
    private static readonly TimeZoneInfo Kst =
        TimeZoneInfo.TryFindSystemTimeZoneById("Asia/Seoul", out var tz)
            ? tz
            : TimeZoneInfo.CreateCustomTimeZone("KST", TimeSpan.FromHours(9), "KST", "KST");

    public ConnectionTracker Tracker => tracker;
    public List<Device> Devices { get; private set; } = [];
    public PairingCode? NewCode { get; private set; }

    private int AccountId => int.Parse(User.FindFirstValue(ClaimTypes.NameIdentifier)!);
    private int Level => int.Parse(User.FindFirstValue("level") ?? "1");
    private int? FilterAccountId => Level == 0 ? null : AccountId;

    public async Task OnGetAsync() => Devices = await deviceService.GetDevicesAsync(FilterAccountId);

    public async Task OnPostCreateCodeAsync()
    {
        NewCode = await deviceService.CreatePairingCodeAsync(AccountId);
        Devices = await deviceService.GetDevicesAsync(FilterAccountId);
    }

    public static string FormatTime(DateTime? utc) =>
        utc is { } t
            ? TimeZoneInfo.ConvertTimeFromUtc(DateTime.SpecifyKind(t, DateTimeKind.Utc), Kst).ToString("MM-dd HH:mm")
            : "없음";
}
