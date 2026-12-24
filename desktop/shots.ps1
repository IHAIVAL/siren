# What the app looks like and how it moves at each scale a PC may have (Shots.kt), on this machine's real screen: pictures and
# the app's own record of its frames, start and drawing go into $Out. Run by .github/workflows/pc-probe.yml.
param([string]$Siren, [string]$Out, [int]$Starts = 6)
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
$lines = @("screen to 1920x1080: $([Screen]::To(1920, 1080))")
foreach ($size in "1500x950", "1920x1080") { foreach ($scale in "1.0", "1.25", "1.5") {
    $here = "$env:TEMP\shots"; Remove-Item -Recurse -Force $here -ErrorAction SilentlyContinue
    $app = Start-Process -PassThru -WorkingDirectory $Siren "$Siren\runtime\bin\javaw.exe" -ArgumentList "-Dsun.java2d.uiScale=$scale", "@app\siren.args", "--shots", "`"$here`"", $size
    if (!$app.WaitForExit(170000)) { $lines += "$size at ${scale}: did not end"; $app.Kill() } else { $lines += "$size at ${scale}: ended with $($app.ExitCode)" }
    Copy-Item "$here\shot_*" $Out
} }
# (12-24: one start of six stood still at a half-painted first page. What comes and goes is looked for by starting many times)
$here = "$env:TEMP\starts"; Remove-Item -Recurse -Force $here -ErrorAction SilentlyContinue
foreach ($n in 1..$Starts) {
    $app = Start-Process -PassThru -WorkingDirectory $Siren "$Siren\runtime\bin\javaw.exe" -ArgumentList "-Dsun.java2d.uiScale=1.25", "@app\siren.args", "--shots", "`"$here`"", "1920x1080", "short"
    if (!$app.WaitForExit(60000)) { $lines += "start ${n}: did not end"; $app.Kill() } elseif ($app.ExitCode) { $lines += "start ${n}: ended with $($app.ExitCode)" }
}
Copy-Item "$here\start_*", "$here\shot_*" $Out
$lines += "started $Starts times"
$lines | Tee-Object "$Out\shots.txt"
if ($lines -match "did not end|ended with [1-9]") { exit 1 }
