param($Out)
$ErrorActionPreference = "Stop"; mkdir -Force $Out | Out-Null
$say = [Collections.Generic.List[string]]::new(); function Say($s) { $say.Add("$s"); Write-Host $s }
$home1 = "$env:LOCALAPPDATA\Siren check"; mkdir -Force "$home1\app", "$home1\out" | Out-Null
Copy-Item -Recurse $env:JAVA_HOME "$home1\runtime"
& "$env:JAVA_HOME\bin\javac" -d "$home1\app" "$PSScriptRoot\Dump.java"
Add-Type -AssemblyName System.Drawing, System.Windows.Forms
$png = [Drawing.Bitmap]::new([Drawing.Image]::FromFile("$PSScriptRoot\..\..\desktop\src\main\resources\siren.png"), 64, 64)
$f = [IO.File]::Create("$home1\app\siren.ico"); [Drawing.Icon]::FromHandle($png.GetHicon()).Save($f); $f.Close()
$u = $home1.Replace('\', '/')
[IO.File]::WriteAllText("$home1\app\open.args", "`"-Dx=$u/out`"`n`"-cp`"`n`"$u/app`"`n`"Dump`"")
$java = "$home1\runtime\bin\javaw.exe"
$command = "`"$java`" `"@$home1\app\open.args`" --open `"%1`""
$classes = "HKCU:\Software\Classes"
function Put($id, $ext, [bool]$verb, [bool]$application) {
    New-Item -Force "$classes\$id\shell\open\command" -Value $command | Out-Null
    New-Item -Force "$classes\$id\DefaultIcon" -Value "$home1\app\siren.ico" | Out-Null
    if ($verb) { New-ItemProperty "$classes\$id\shell\open" -Name FriendlyAppName -Value "Siren" | Out-Null }
    if ($application) { New-Item -Force "$classes\$id\Application" | Out-Null
        New-ItemProperty "$classes\$id\Application" -Name ApplicationName -Value "Siren" | Out-Null
        New-ItemProperty "$classes\$id\Application" -Name ApplicationIcon -Value "$home1\app\siren.ico,0" | Out-Null
        New-ItemProperty "$classes\$id\Application" -Name AppUserModelID -Value "io.github.ihaival.siren.probe" | Out-Null }
    New-Item -Force "$classes\$ext\OpenWithProgids" | Out-Null
    New-ItemProperty "$classes\$ext\OpenWithProgids" -Name $id -PropertyType None -Value ([byte[]]@()) | Out-Null
}
Put "Siren.Bare" ".wav" $false $false
Put "Siren.Verb" ".flac" $true $false
Put "Siren.App" ".mp3" $false $true
Put "Siren.Both" ".ogg" $true $true
Add-Type -TypeDefinition @'
using System; using System.Text; using System.Runtime.InteropServices; using System.Collections.Generic;
[ComImport, Guid("973810ae-9599-4b88-9e4d-6ee98c9552da"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] public interface IEnumAssocHandlers { [PreserveSig] int Next(uint n, out IAssocHandler h, out uint got); }
[ComImport, Guid("F04061AC-1659-4a3f-A954-775AA57FC083"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] public interface IAssocHandler {
  [PreserveSig] int GetName([MarshalAs(UnmanagedType.LPWStr)] out string s); [PreserveSig] int GetUIName([MarshalAs(UnmanagedType.LPWStr)] out string s);
  [PreserveSig] int GetIconLocation([MarshalAs(UnmanagedType.LPWStr)] out string s, out int i); [PreserveSig] int IsRecommended(); }
[StructLayout(LayoutKind.Sequential, CharSet=CharSet.Unicode)] public struct SEI { public int cb; public uint mask; public IntPtr hwnd; public string verb, file, args, dir; public int show; public IntPtr inst, idl; public string cls; public IntPtr key; public uint hot; public IntPtr icon, proc; }
public static class A {
  [DllImport("shell32", CharSet=CharSet.Unicode)] static extern int SHAssocEnumHandlers(string ext, int filter, out IEnumAssocHandlers e);
  [DllImport("shlwapi", CharSet=CharSet.Unicode)] static extern int AssocQueryStringW(int f, int s, string a, string x, StringBuilder o, ref int n);
  [DllImport("shell32", CharSet=CharSet.Unicode, SetLastError=true)] static extern bool ShellExecuteExW(ref SEI i);
  [DllImport("shell32")] public static extern void SHChangeNotify(int e, uint f, IntPtr a, IntPtr b);
  public static string Ask(string id, int what) { var b = new StringBuilder(1024); int n = 1024; int r = AssocQueryStringW(0, what, id, null, b, ref n); return r == 0 ? b.ToString() : "0x" + r.ToString("x"); }
  public static List<string> List(string ext) { var l = new List<string>(); IEnumAssocHandlers e; int r = SHAssocEnumHandlers(ext, 0, out e); if (r != 0) { l.Add("0x" + r.ToString("x")); return l; }
    IAssocHandler h; uint g; while (e.Next(1, out h, out g) == 0 && g == 1) { string n, u, i; int x; h.GetName(out n); h.GetUIName(out u); h.GetIconLocation(out i, out x); l.Add("name=" + n + " | shown=" + u + " | icon=" + i + "," + x + " | recommended=" + (h.IsRecommended() == 0)); } return l; }
  public static string Open(string cls, string file, string dir) { var i = new SEI(); i.cb = Marshal.SizeOf(typeof(SEI)); i.mask = 1 | 0x100; i.verb = "open"; i.cls = cls; i.file = file; i.dir = dir; i.show = 1; return ShellExecuteExW(ref i) ? "opened" : "refused " + Marshal.GetLastWin32Error(); }
}
'@
[A]::SHChangeNotify(0x08000000, 0, 0, 0); Start-Sleep 2
foreach ($id in "Siren.Bare", "Siren.Verb", "Siren.App", "Siren.Both") { Say "$id`: friendlyapp=$([A]::Ask($id, 4)) exe=$([A]::Ask($id, 2)) icon=$([A]::Ask($id, 15)) appicon=$([A]::Ask($id, 23))" }
foreach ($e in ".wav", ".flac", ".mp3", ".ogg") { Say "== $e"; [A]::List($e) | ForEach-Object { Say "  $_" } }
$music = "$env:TEMP\my music"; mkdir -Force $music | Out-Null
foreach ($n in "plain.ogg", "with space & 100% (1).ogg", "夜に駆ける 한글.ogg", "emoji 🎵.ogg") { Set-Content -LiteralPath "$music\$n" "x"; Say "$n -> $([A]::Open('Siren.Both', "$music\$n", $music))"; Start-Sleep 3 }
Get-ChildItem "$home1\out" | ForEach-Object { Say "--- $($_.Name)"; Get-Content $_.FullName | ForEach-Object { Say $_ } }
function Picture($name) { $s = [Windows.Forms.Screen]::PrimaryScreen.Bounds; $b = [Drawing.Bitmap]::new($s.Width, $s.Height); [Drawing.Graphics]::FromImage($b).CopyFromScreen(0, 0, 0, 0, $b.Size); $b.Save("$Out\$name.png") }
foreach ($e in "ogg", "mp3", "flac", "wav") { Set-Content "$music\song.$e" "x"; Start-Process rundll32.exe -ArgumentList "shell32.dll,OpenAs_RunDLL $music\song.$e"; Start-Sleep 8; Picture "openwith_$e"; Get-Process OpenWith, rundll32 -ErrorAction SilentlyContinue | Stop-Process -Force; Start-Sleep 1 }
$say | Set-Content -Encoding utf8 "$Out\open.txt"
