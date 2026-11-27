param([string]$Titulo, [int]$X, [int]$Y)
# Envia um clique esquerdo (mensagens WM_*) para a janela do PT em ($X,$Y) relativos ao canto da janela, sem mover o mouse real.
Add-Type @"
using System; using System.Runtime.InteropServices; using System.Text;
public class PC {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  public delegate bool EnumProc(IntPtr h, IntPtr p);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc f, IntPtr p);
  [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
  [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X, Y; }
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool ScreenToClient(IntPtr h, ref POINT p);
  [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint m, IntPtr w, IntPtr l);
}
"@
[PC]::SetProcessDPIAware() | Out-Null
$script:alvo = [IntPtr]::Zero
$cb = [PC+EnumProc]{ param($h, $p)
  if ([PC]::IsWindowVisible($h)) { $sb = New-Object Text.StringBuilder 256; [PC]::GetWindowText($h, $sb, 256) | Out-Null; if ($sb.ToString() -eq $Titulo) { $script:alvo = $h; return $false } }
  return $true }
[PC]::EnumWindows($cb, [IntPtr]::Zero) | Out-Null
if ($script:alvo -eq [IntPtr]::Zero) { Write-Output "janela '$Titulo' não encontrada"; exit 1 }
$r = New-Object PC+RECT; [PC]::GetWindowRect($script:alvo, [ref]$r) | Out-Null
$pt = New-Object PC+POINT; $pt.X = $r.L + $X; $pt.Y = $r.T + $Y
[PC]::ScreenToClient($script:alvo, [ref]$pt) | Out-Null
$lp = [IntPtr](($pt.Y -shl 16) -bor ($pt.X -band 0xFFFF))
[PC]::PostMessage($script:alvo, 0x0200, [IntPtr]0, $lp) | Out-Null   # WM_MOUSEMOVE
Start-Sleep -Milliseconds 80
[PC]::PostMessage($script:alvo, 0x0201, [IntPtr]1, $lp) | Out-Null   # WM_LBUTTONDOWN
Start-Sleep -Milliseconds 80
[PC]::PostMessage($script:alvo, 0x0202, [IntPtr]0, $lp) | Out-Null   # WM_LBUTTONUP
Write-Output ("clique em cliente {0},{1}" -f $pt.X, $pt.Y)
