// 아이디·비밀번호로 계정을 생성하는 등록 페이지
using Latch.Server.Data;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.EntityFrameworkCore;

namespace Latch.Server.Pages;

[EnableRateLimiting("auth")]
public class RegisterModel(LatchDb db, IPasswordHasher<AdminAccount> hasher) : PageModel
{
    [BindProperty] public string Username { get; set; } = "";
    [BindProperty] public string Password { get; set; } = "";
    [BindProperty] public string Confirm { get; set; } = "";
    public string? Error { get; private set; }

    public IActionResult OnGet() =>
        User.Identity?.IsAuthenticated == true ? RedirectToPage("/Index") : Page();

    public async Task<IActionResult> OnPostAsync()
    {
        var name = Username.Trim();
        if (name.Length < 2 || name.Length > 32) Error = "아이디는 2~32자여야 합니다.";
        else if (Password.Length < 8) Error = "비밀번호는 8자 이상이어야 합니다.";
        else if (Password != Confirm) Error = "비밀번호가 일치하지 않습니다.";
        else if (await db.Admins.AnyAsync(a => a.Username == name)) Error = "이미 사용 중인 아이디입니다.";
        if (Error is not null) return Page();

        var account = new AdminAccount { Username = name };
        account.PasswordHash = hasher.HashPassword(account, Password);
        db.Admins.Add(account);
        await db.SaveChangesAsync();
        return RedirectToPage("/Login");
    }
}
