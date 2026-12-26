# Siren's way onto a PC and away again, on a real Windows, with the folder that is handed over (PcPlace.kt): from an unpacked zip to
# its place, a newer one over it while it runs, one that cannot start (the one before must come back), and away through the same
# Uninstall.cmd that Windows starts. All of it in a folder, an entry and a line of its own ("Siren (check)").
#   pwsh desktop/place-check.ps1 -Siren <folder> -In <folder to do it in> -Out <folder for what it says>       ends with 1 when something is wrong
param([Parameter(Mandatory)][string]$Siren, [Parameter(Mandatory)][string]$In, [Parameter(Mandatory)][string]$Out)
$ErrorActionPreference = "Stop"
$root = "$In\Programs\Siren"; $line = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\Siren (check)"
$lines = [System.Collections.Generic.List[string]]::new(); $script:wrong = $false
function Say($s) { $lines.Add("$s"); Write-Host $s }
# On GitHub: how far it has come and what the machine has left, put on u1-shots at once. (12-25: four times in some seventeen runs the
# machine went away in the middle of this, and everything it had said with it)
$token = $env:KEEP_TOKEN; Remove-Item Env:KEEP_TOKEN -ErrorAction SilentlyContinue; $script:far = 0
function Far($where) {
    if (!$token) { return }
    $script:far++
    try {
        $os = Get-CimInstance Win32_OperatingSystem; $sha = "$env:GITHUB_SHA".Substring(0, 7)
        $most = Get-Process | Sort-Object WorkingSet64 -Descending | Select-Object -First 5 | ForEach-Object { "$($_.Name) $([int]($_.WorkingSet64 / 1MB))" }
        $text = "$((Get-Date).ToUniversalTime().ToString('HH:mm:ss'))Z $where`nmemory free $([int]($os.FreePhysicalMemory / 1KB)) MB, to promise $([int]($os.FreeVirtualMemory / 1KB)) MB, disk free $([int]((Get-PSDrive C).Free / 1MB)) MB, $((Get-Process).Count) programs`n$($most -join ', ')`n"
        $body = @{ message = "Siren PC for ${sha}: $where"; branch = "u1-shots"; content = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($text)) } | ConvertTo-Json
        # (GitHub refuses one that comes together with another push to the branch)
        foreach ($n in 1..4) { try { Invoke-RestMethod -Method Put -TimeoutSec 15 -Uri "https://api.github.com/repos/$env:GITHUB_REPOSITORY/contents/pc/check-$sha/far-$env:GITHUB_RUN_ID-$env:GITHUB_RUN_ATTEMPT-$($script:far).txt" -Headers @{ Authorization = "Bearer $token" } -ContentType "application/json" -Body $body | Out-Null; break } catch { if ($n -eq 4) { throw }; Start-Sleep 1 } }
    } catch { Write-Host "      (not kept: $($_.Exception.Message))" }
}
# (when a line of this file itself fails: what was said until then is kept)
trap { Say "FAIL  this check stopped: $_"; $lines | Set-Content -Encoding utf8 "$Out\place.txt"; exit 1 }
function Must($what, $ok) { if ($ok) { Say "ok    $what" } else { Say "FAIL  $what"; $script:wrong = $true } }
function Until($seconds, [scriptblock]$is) { foreach ($i in 1..($seconds * 4)) { if (& $is) { return $true }; Start-Sleep -Milliseconds 250 }; return $false }
function Running { @(Get-Process javaw -ErrorAction SilentlyContinue | Where-Object { $_.Path -like "$In\*" }) }
function Version { if (Test-Path "$root\current\app\version.txt") { (Get-Content "$root\current\app\version.txt" -Raw).Trim() } else { "none" } }
function Listed { (Get-ItemProperty $line -ErrorAction SilentlyContinue).DisplayVersion }
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type -Namespace W -Name U -MemberDefinition @'
[System.Runtime.InteropServices.DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
[System.Runtime.InteropServices.DllImport("user32.dll")] public static extern bool GetWindowRect(System.IntPtr w, int[] r);
[System.Runtime.InteropServices.DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
[System.Runtime.InteropServices.DllImport("user32.dll")] public static extern void mouse_event(uint f, int x, int y, uint d, System.UIntPtr e);
'@
[W.U]::SetProcessDPIAware() | Out-Null
function Picture($name) {
    $s = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
    $b = [System.Drawing.Bitmap]::new($s.Width, $s.Height)
    [System.Drawing.Graphics]::FromImage($b).CopyFromScreen(0, 0, 0, 0, $b.Size)
    $b.Save("$Out\$name.png")
}
# A newer version, fetched and unpacked (a whole folder at once, as PcPlace.unpack does it: a running Siren clears half ones away)
function Waiting($version) {
    Copy-Item -Recurse $Siren "$In\coming"
    [IO.File]::WriteAllText("$In\coming\app\version.txt", $version)
    Move-Item "$In\coming" "$root\new"
}
# [from]'s own Java takes its folder to the place, as a press in the settings starts it
function Place($from) {
    $t = [Diagnostics.Stopwatch]::StartNew()
    $p = Start-Process -PassThru -WorkingDirectory $from "$from\runtime\bin\javaw.exe" -ArgumentList "@app\siren.args", "--place", "0", "--within", "`"$In`""
    Start-Sleep 3; Picture "placing"
    if (!$p.WaitForExit(300000)) { Say "FAIL  the move did not end"; $script:wrong = $true }
    $script:took = $t.Elapsed.TotalSeconds
    Say ("      {0:n1} s" -f $script:took)
}

mkdir -Force $In | Out-Null
$own = (Get-Content "$Siren\app\version.txt" -Raw).Trim()
Say "Siren $own, from an unpacked folder"
Place $Siren
Must "it lies at its place: $(Version)" ((Version) -eq $own)
Must "it has shown its window" (Test-Path "$root\up")
Must "it runs from there" ((Running).Count -eq 1)
Must "the Start menu has it" (Test-Path "$In\Menu\Siren.lnk")
$link = (New-Object -ComObject WScript.Shell).CreateShortcut("$In\Menu\Siren.lnk")
Must "and leads there: $($link.TargetPath) $($link.Arguments)" ($link.TargetPath -eq "$root\current\runtime\bin\javaw.exe" -and $link.WorkingDirectory -eq "$root\current" -and (Test-Path ($link.IconLocation -replace ',0$')))
Must "Windows' list of apps has it: $(Listed)" ((Listed) -eq $own)
Running | Stop-Process -Force
Start-Sleep 2; Remove-Item "$root\up"
Start-Process "$In\Menu\Siren.lnk"
Must "it starts from the Start menu" (Until 60 { Test-Path "$root\up" })
# What Java itself says of its start ([log]): how many classes it took from the archive, what it says of that, and where the time went
function Story($how, $log) {
    $all = Get-Content $log
    $loads = @($all | Where-Object { $_ -like "*source:*" })
    $script:read = @($loads | Where-Object { $_ -like "*shared objects file*" }).Count
    $story = @("$how`: $($loads.Count) classes, $script:read of them read ahead") + @($all | Where-Object { $_ -notlike "*source:*" -and $_ -notlike "*] ok" -and $_ -notlike "*checking shared*" } | Select-Object -First 60 | ForEach-Object { $_.Substring(0, [Math]::Min(400, $_.Length)) })
    $steps = @($all | Select-String '^\[(\d+\.\d+)s\](.*)$' | ForEach-Object { [pscustomobject]@{ at = [double]$_.Matches[0].Groups[1].Value; what = $_.Matches[0].Groups[2].Value } })
    $waits = for ($i = 1; $i -lt $steps.Count; $i++) { [pscustomobject]@{ took = $steps[$i].at - $steps[$i - 1].at; at = $steps[$i - 1].at; from = $steps[$i - 1].what; to = $steps[$i].what } }
    $story += "the longest steps:"
    $story += $waits | Sort-Object took -Descending | Select-Object -First 25 | Sort-Object at | ForEach-Object { "{0:n3} s +{1:n3}  {2} -> {3}" -f $_.at, $_.took, $_.from, $_.to }
    $story + "" | Add-Content -Encoding utf8 "$Out\start.txt"
}
Far "placed and started; the clock and the starts next"
# (the user's clock, not the one the archive was made by: dates of files must not turn on it)
$zone = tzutil /g; if ($env:CI) { tzutil /s "Korea Standard Time" }
# How long until it shows itself, with the classes read ahead (app\siren.jsa) and as it would be without them
$with = Get-Content "$root\current\app\siren.args"
$with | Select-Object -Skip 1 | Set-Content "$root\current\app\without.args"
$ms = @{ siren = @(); without = @() }
foreach ($i in 1..4) { foreach ($how in "without", "siren") {
    Running | Stop-Process -Force
    Start-Sleep 2; Remove-Item "$root\up"
    $t = [Diagnostics.Stopwatch]::StartNew()
    Start-Process -WorkingDirectory "$root\current" "$root\current\runtime\bin\javaw.exe" -ArgumentList "@app\$how.args", "--within", "`"$In`""
    foreach ($n in 1..1200) { if (Test-Path "$root\up") { break }; Start-Sleep -Milliseconds 50 }
    # (the first of each reads its files into Windows' memory)
    if ($i -gt 1) { $ms[$how] += $t.ElapsedMilliseconds }
} }
foreach ($how in "without", "siren") {
    Running | Stop-Process -Force
    Start-Sleep 2; Remove-Item "$root\up"
    Start-Process -WorkingDirectory "$root\current" "$root\current\runtime\bin\javaw.exe" -ArgumentList "-Xlog:class+load,class+path,cds*:file=start.log:uptime", "@app\$how.args", "--within", "`"$In`""
    Until 60 { Test-Path "$root\up" } | Out-Null
    Running | Stop-Process -Force
    Start-Sleep 2; Story $how "$root\current\start.log"; Remove-Item "$root\current\start.log*"
}
Must "the classes read ahead are used: $script:read" ($with[0] -like "*SharedArchiveFile=*" -and $script:read -gt 3000)
Say "      until its window has a picture: with the classes read ahead $($ms.siren -join ', ') ms, without $($ms.without -join ', ') ms"
Remove-Item "$root\current\app\without.args"
if ($env:CI) { tzutil /s $zone }

Start-Process "$In\Menu\Siren.lnk"
Until 60 { Test-Path "$root\up" } | Out-Null

Far "the starts are timed; a newer one next"
Say "a newer one, while that one runs"
Waiting "99.0.0"
Place "$root\new"
Must "it took the place: $(Version), $(Listed)" ((Version) -eq "99.0.0" -and (Listed) -eq "99.0.0")
Must "one runs" ((Running).Count -eq 1)
Must "what was left behind goes" (Until 60 { !(Test-Path "$root\old") -and !(Test-Path "$root\new") })
Far "the newer one is there; Defender next"
& "$PSScriptRoot\scan.ps1" -Path $root -Report "$Out\defender_placed.txt"
Must "Defender finds nothing in it" ($LASTEXITCODE -eq 0)

# (as on the user's PC on 12-23: Siren opened without it, and only YouTube Music's songs did not play)
Far "Defender is done; a file missing next"
Say "one with a file missing"
Waiting "99.0.5"
$jar = Get-ChildItem "$root\new\app" -Filter ktor-client-core*.jar | Select-Object -First 1
if (!$jar) { throw "no such file to leave out" }
$jar | Remove-Item
Far "it is copied and lacks a file; its start next"
Place "$root\new"
Far "it has ended"
Must "without $($jar.Name) it takes no place: $(Version), $(Listed)" ($jar -and (Version) -eq "99.0.0" -and (Listed) -eq "99.0.0")
Must "the one before runs" (Until 60 { (Running).Count -eq 1 })
Start-Sleep 8; Picture "missing"
Far "the one before is seen; it ends next"
Running | Stop-Process -Force; Start-Sleep 2
Far "it is ended; the folder that lacks a file goes next"
# (Java's own files are read-only)
if (Test-Path "$root\new") { Remove-Item -Recurse -Force "$root\new" }

Far "one that cannot start next"
Say "one that cannot start"
Waiting "99.1.0"
Get-ChildItem -Recurse "$root\new\app" -Filter siren_ffi.dll | Remove-Item
# (not on its list either: this one is to be tried, and to fail)
$list = Get-Content "$root\new\app\files.txt"
$list | Where-Object { $_ -notlike "*siren_ffi.dll" } | Set-Content "$root\new\app\files.txt"
Must "the list of its files names the core's library" (($list -like "*siren_ffi.dll").Count -eq 1)
Place "$root\new"
Must "the one before is back: $(Version), $(Listed)" ((Version) -eq "99.0.0" -and (Listed) -eq "99.0.0")
Must "without a long wait for a window that cannot come" ($script:took -lt 60)
Must "and runs" (Until 60 { (Running).Count -eq 1 })
Start-Sleep 8; Picture "fell_back"

Far "away next"
Say "away"
$said = (Get-ItemProperty $line).UninstallString
cmd /c $said
$asks = $null
Must "it asks" (Until 60 { $script:asks = Get-Process javaw -ErrorAction SilentlyContinue | Where-Object MainWindowTitle -like "Siren ?*" | Select-Object -First 1; $script:asks })
Start-Sleep 3; Picture "leave"
Must "nothing is gone before the answer" ((Version) -eq "99.0.0")
if ($script:asks) {
    $r = [int[]]::new(4); [W.U]::GetWindowRect($script:asks.MainWindowHandle, $r) | Out-Null
    [W.U]::SetCursorPos($r[2] - 118, $r[3] - 52) | Out-Null
    Start-Sleep -Milliseconds 300
    [W.U]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 80; [W.U]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero)
}
Must "its folder is gone" (Until 90 { !(Test-Path $root) })
if (Test-Path $root) { Get-ChildItem -Recurse $root | Select-Object -First 20 | ForEach-Object { Say "      left: $($_.FullName)" } }
Must "so are the entry and the line" (!(Test-Path "$In\Menu\Siren.lnk") -and !(Test-Path $line))
Must "none runs" ((Running).Count -eq 0)
Must "what Siren kept of the user's is still there" ((Get-ChildItem "$In\data" -Recurse -File).Count -gt 0)
Picture "gone"
Far "all done"
$lines | Set-Content -Encoding utf8 "$Out\place.txt"
exit $(if ($script:wrong) { 1 } else { 0 })
