param([string]$Saida = '', [string]$Titulo = '', [switch]$Listar)
# Lista as janelas visíveis do Packet Tracer ou captura uma delas com PrintWindow (funciona mesmo atrás de outras janelas).
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices; using System.Text;
public class PJ {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  public delegate bool EnumProc(IntPtr h, IntPtr p);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc f, IntPtr p);
  [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr h);
  [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
  [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint f);
}
"@
[PJ]::SetProcessDPIAware() | Out-Null
$pids = @(Get-Process PacketTracer -ErrorAction SilentlyContinue | ForEach-Object { [uint32]$_.Id })
$script:lista = New-Object System.Collections.ArrayList
$cb = [PJ+EnumProc]{ param($h, $p)
  $pp = [uint32]0; [PJ]::GetWindowThreadProcessId($h, [ref]$pp) | Out-Null
  if ($pids -contains $pp -and [PJ]::IsWindowVisible($h)) {
    $sb = New-Object Text.StringBuilder 256; [PJ]::GetWindowText($h, $sb, 256) | Out-Null
    $r = New-Object PJ+RECT; [PJ]::GetWindowRect($h, [ref]$r) | Out-Null
    [void]$script:lista.Add([pscustomobject]@{ H = $h; Titulo = $sb.ToString(); X = $r.L; Y = $r.T; W = $r.R - $r.L; A = $r.B - $r.T; Min = [PJ]::IsIconic($h) })
  }
  return $true }
[PJ]::EnumWindows($cb, [IntPtr]::Zero) | Out-Null
if ($Listar) { $script:lista | Where-Object { $_.Titulo -ne '' } | ForEach-Object { "{0} | {1},{2} {3}x{4} min={5}" -f $_.Titulo, $_.X, $_.Y, $_.W, $_.A, $_.Min }; exit 0 }
$j = $script:lista | Where-Object { $_.Titulo -eq $Titulo } | Select-Object -First 1
if (-not $j) { Write-Output "janela '$Titulo' não encontrada"; exit 1 }
$bmp = New-Object Drawing.Bitmap $j.W, $j.A
$g = [Drawing.Graphics]::FromImage($bmp); $hdc = $g.GetHdc()
$ok = [PJ]::PrintWindow($j.H, $hdc, 2)
$g.ReleaseHdc($hdc); $g.Dispose()
$bmp.Save($Saida, [Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
Write-Output ("ok={0} {1} {2}x{3}" -f $ok, $Saida, $j.W, $j.A)
