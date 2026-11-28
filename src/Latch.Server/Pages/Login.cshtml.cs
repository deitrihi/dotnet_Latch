// 아이디·비밀번호를 검증하고 인증 쿠키를 발급하는 로그인 페이지
using System.Security.Claims;
using Latch.Server.Data;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.EntityFrameworkCore;

namespace Latch.Server.Pages;

[EnableRateLimiting("auth")]
public class LoginModel(LatchDb db, IPasswordHasher<AdminAccount> hasher) : PageModel
{
    [BindProperty] public string Username { get; set; } = "";
    [BindProperty] public string Password { get; set; } = "";
    public string? Error { get; private set; }

    public IActionResult OnGet() => Page();

    public async Task<IActionResult> OnPostAsync(string? returnUrl)
    {
        var name = Username.Trim();
        var admin = await db.Admins.FirstOrDefaultAsync(a => a.Username == name);
        if (admin is null || hasher.VerifyHashedPassword(admin, admin.PasswordHash, Password) == PasswordVerificationResult.Failed)
        {
            Error = "아이디 또는 비밀번호가 올바르지 않습니다.";
            return Page();
        }

        var claims = new[]
        {
            new Claim(ClaimTypes.NameIdentifier, admin.Id.ToString()),
            new Claim(ClaimTypes.Name, admin.Username),
            new Claim("level", admin.Level.ToString()),
        };
        var identity = new ClaimsIdentity(claims, CookieAuthenticationDefaults.AuthenticationScheme);
        await HttpContext.SignInAsync(new ClaimsPrincipal(identity),
            new AuthenticationProperties { IsPersistent = true });

        return LocalRedirect(Url.IsLocalUrl(returnUrl) ? returnUrl : "/");
    }
}
