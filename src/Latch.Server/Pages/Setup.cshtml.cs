// /Setup은 /Register로 대체됨. 하위 호환을 위한 리다이렉트만 남긴다.
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace Latch.Server.Pages;

public class SetupModel : PageModel
{
    public IActionResult OnGet() => RedirectToPage("/Register");
    public IActionResult OnPost() => RedirectToPage("/Register");
}
