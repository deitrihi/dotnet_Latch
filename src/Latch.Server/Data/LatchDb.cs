// 부모 계정·디바이스·페어링 코드를 저장하는 SQLite DbContext
using Microsoft.EntityFrameworkCore;

namespace Latch.Server.Data;

public class LatchDb(DbContextOptions<LatchDb> options) : DbContext(options)
{
    public DbSet<AdminAccount> Admins => Set<AdminAccount>();
    public DbSet<Device> Devices => Set<Device>();
    public DbSet<PairingCode> PairingCodes => Set<PairingCode>();

    protected override void OnModelCreating(ModelBuilder b)
    {
        b.Entity<AdminAccount>().HasIndex(a => a.Username).IsUnique();
        b.Entity<Device>().HasIndex(d => d.TokenHash).IsUnique();
        b.Entity<PairingCode>().HasKey(p => p.Code);
    }
}

/// <summary>계정. 아이디·비밀번호 해시 보관.</summary>
public class AdminAccount
{
    public int Id { get; set; }
    public string Username { get; set; } = "";
    public string PasswordHash { get; set; } = "";
    /// <summary>0 = admin (권한 체크 없음), 1 = 일반 사용자. 신규 가입 기본값.</summary>
    public int Level { get; set; } = 1;
}

public class Device
{
    public Guid Id { get; set; }
    /// <summary>이 디바이스를 소유한 계정 ID.</summary>
    public int AccountId { get; set; }
    public string Name { get; set; } = "";
    /// <summary>DevicePlatform 값 (windows | android).</summary>
    public string Platform { get; set; } = Latch.Shared.DevicePlatform.Windows;
    /// <summary>디바이스 토큰의 SHA-256. 원문 토큰은 저장하지 않는다.</summary>
    public string TokenHash { get; set; } = "";
    public DateTime CreatedAtUtc { get; set; }
    public DateTime? LastSeenAtUtc { get; set; }

    public long PolicyVersion { get; set; }
    public bool Locked { get; set; }
    public string LockMessage { get; set; } = "";
    /// <summary>줄바꿈으로 구분된 목록.</summary>
    public string BlockedApps { get; set; } = "";
    public string BlockedDomains { get; set; } = "";

    /// <summary>가장 최근 연결 목록 (ConnectionSnapshot JSON).</summary>
    public string? LastSnapshotJson { get; set; }
}

public class PairingCode
{
    public string Code { get; set; } = "";
    /// <summary>이 코드를 발급한 계정 ID.</summary>
    public int AccountId { get; set; }
    public DateTime ExpiresAtUtc { get; set; }
}
