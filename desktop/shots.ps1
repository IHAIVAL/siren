# What the app looks like and how it moves at each scale a PC may have (Shots.kt), on this machine's real screen: pictures and
# the app's own record of its frames, start and drawing go into $Out. Run by .github/workflows/pc-probe.yml.
param([string]$Siren, [string]$Out, [int]$Starts = 20)
# (CI's screen has 1024x768 px: too small for the windows people have)
Add-Type @'
using System;
using System.Runtime.InteropServices;
public static class Screen {
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    public struct Mode {
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Device;
        public ushort Spec, Driver, Size, Extra; public uint Fields; public int X, Y; public uint Turned, Fixed;
        public short Color, Duplex, YRes, TT, Collate;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Form;
        public ushort Dpi; public uint Bits, Width, Height, Flags, Hz, IcmMethod, IcmIntent, Media, Dither, R1, R2, PanWidth, PanHeight;
    }
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern bool EnumDisplaySettings(string device, int n, ref Mode m);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int ChangeDisplaySettings(ref Mode m, int flags);
    public static string To(uint width, uint height) {
        var m = new Mode(); m.Size = (ushort)Marshal.SizeOf(typeof(Mode));
        for (int n = 0; EnumDisplaySettings(null, n, ref m); n++)
            if (m.Width == width && m.Height == height && m.Bits == 32) return "said " + ChangeDisplaySettings(ref m, 0);
        return "has no such size";
    }
}
'@
# (written as it goes: a step that is stopped halfway still leaves what it had)
function Say([string]$line) { Write-Host $line; Add-Content "$Out\shots.txt" $line }
function Run([string]$name, [string]$scale, [string]$to, [int]$wait, [string[]]$with) {
    $since = Get-Date
    $app = Start-Process -PassThru -WorkingDirectory $Siren "$Siren\runtime\bin\javaw.exe" -ArgumentList (@("-Dsun.java2d.uiScale=$scale", "@app\siren.args", "--shots", "`"$to`"") + $with)
    $null = $app.Handle # (without it the exit code is not kept)
    $how = if ($app.WaitForExit($wait)) { "ended with $($app.ExitCode)" } else { $app.Kill(); "did not end" }
    Copy-Item "$to\shot_*", "$to\start_*", "$to\resize_*" $Out -ErrorAction SilentlyContinue
    Say "${name}: $how after $([int]((Get-Date) - $since).TotalSeconds) s"
}
Say "screen to 1920x1080: $([Screen]::To(1920, 1080))"
foreach ($size in "1500x950", "1920x1080") { foreach ($scale in "1.0", "1.25", "1.5") {
    $here = "$env:TEMP\shots"; Remove-Item -Recurse -Force $here -ErrorAction SilentlyContinue
    Run "$size at $scale" $scale $here 170000 @($size)
} }
# (12-27: the picture came after the window's edge while its size was pulled at, most of all in the small window)
foreach ($scale in "1.0", "1.25", "1.5") {
    $here = "$env:TEMP\pull"; Remove-Item -Recurse -Force $here -ErrorAction SilentlyContinue
    Run "pulled at $scale" $scale $here 170000 @("1500x950", "pull")
}
# (12-24: one start of six stood still at a half-painted first page. What comes and goes is looked for by starting many times)
$here = "$env:TEMP\starts"; Remove-Item -Recurse -Force $here -ErrorAction SilentlyContinue
foreach ($n in 1..$Starts) { Run "start $n of $Starts" "1.25" $here 60000 @("1920x1080", "short") }
if ((Get-Content "$Out\shots.txt") -match "did not end|ended with (?!0 )") { exit 1 }
