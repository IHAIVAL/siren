# Has Windows' own antivirus look at a finished PC build the way a user's PC would: as a download, with its cloud asked.
# Nothing is sent but what Defender asks its cloud about (no samples), nothing is removed, nothing is excluded.
#   pwsh desktop/scan.ps1 -Path <folder or file> [-Path …]      ends with 1 when something was found, 2 when it could not look
param([Parameter(Mandatory)][string[]]$Path, [string]$Report = "")
$ErrorActionPreference = "Stop"
$lines = [System.Collections.Generic.List[string]]::new()
function Say($s) { $lines.Add("$s"); Write-Host $s }
function Done($code) { if ($Report) { $lines | Set-Content -Encoding utf8 $Report }; exit $code }

# (the build machines come with it half off and with whole drives left out)
$p = Get-MpPreference
foreach ($x in @($p.ExclusionPath)) { if ($x) { Remove-MpPreference -ExclusionPath $x } }
foreach ($x in @($p.ExclusionProcess)) { if ($x) { Remove-MpPreference -ExclusionProcess $x } }
Set-MpPreference -MAPSReporting Advanced -SubmitSamplesConsent NeverSend -DisableRealtimeMonitoring $false `
    -DisableBlockAtFirstSeen $false -DisableIOAVProtection $false -DisableBehaviorMonitoring $false -PUAProtection Enabled
# (an update may bring a new engine, and Defender goes away for a moment to start it)
foreach ($try in 1..3) { try { Update-MpSignature; break } catch { Say "(signatures, try $($try): $($_.Exception.Message.Trim()))"; Start-Sleep 20 } }
$s = $null
foreach ($try in 1..30) {
    try { $s = Get-MpComputerStatus; if ($s.AMServiceEnabled -and $s.RealTimeProtectionEnabled) { break } } catch { $s = $null }
    Start-Sleep 5
}
if (!$s) { Say "FAIL Defender does not answer"; Done 2 }
$defender = Get-ChildItem "$env:ProgramData\Microsoft\Windows Defender\Platform\*\MpCmdRun.exe" -ErrorAction SilentlyContinue |
    Where-Object { $_.Directory.Name -match '^\d+(\.\d+)+' } | Sort-Object { [version]($_.Directory.Name -replace '-.*') } | Select-Object -Last 1
$defender = if ($defender) { $defender.FullName } else { "$env:ProgramFiles\Windows Defender\MpCmdRun.exe" }
if (!(Test-Path $defender)) { Say "FAIL no Defender here"; Done 2 }

Say "Defender $($s.AMProductVersion), engine $($s.AMEngineVersion), signatures $($s.AntivirusSignatureVersion) of $($s.AntivirusSignatureLastUpdated.ToString('u')); real time $($s.RealTimeProtectionEnabled), $($s.AMRunningMode)"
Say ("cloud: " + ((& $defender -ValidateMapsConnection | Out-String).Trim() -replace '\s+', ' '))

# (as a browser marks what it downloaded; the packager leaves the program itself read-only)
foreach ($f in $Path | ForEach-Object { Get-ChildItem $_ -Recurse -File } | Where-Object Extension -in ".exe", ".dll", ".jar", ".zip") {
    $f.IsReadOnly = $false
    Set-Content -LiteralPath $f.FullName -Stream Zone.Identifier -Value "[ZoneTransfer]`r`nZoneId=3"
}

$found = $false
foreach ($level in "Default", "High") {
    Set-MpPreference -CloudBlockLevel $level
    Start-Sleep 3
    foreach ($one in $Path) {
        $one = (Resolve-Path $one).Path
        $said = (& $defender -Scan -ScanType 3 -File $one -DisableRemediation | Out-String)
        $code = $LASTEXITCODE
        Say "$level, $([IO.Path]::GetFileName($one)): $(if ($code -eq 0) { 'nothing found' } else { "ended with $code" })"
        if ($code -ne 0) { $found = $true; ($said -split "`r?`n") | Where-Object { $_.Trim() } | ForEach-Object { Say "    $_" } }
    }
}
# What Defender met anywhere else on this machine counts too, but for one thing: a program of the build machine itself that was
# running before this job began (GitHub's own provjobd.exe, 12-26). All must be so: nothing of it lies in our folders, and
# each process it names started before the job's worker. Whatever cannot be told counts as found.
$worker = Get-Process Runner.Worker -ErrorAction SilentlyContinue | Sort-Object StartTime | Select-Object -First 1
$ours = @($Path | ForEach-Object { (Resolve-Path $_).Path }) + @((Get-Location).Path)
function BeforeUs($d) {
    if (!$worker) { return $false }
    $all = @($d.Resources)
    foreach ($r in $all) { foreach ($o in $ours) { if ("$r".IndexOf($o, [StringComparison]::OrdinalIgnoreCase) -ge 0) { return $false } } }
    $starts = @($all | ForEach-Object { if ("$_" -match 'ProcessStart:(\d+)') { [DateTime]::FromFileTimeUtc([long]$Matches[1]) } })
    if ($starts.Count -eq 0) { return $false }
    return @($starts | Where-Object { $_ -ge $worker.StartTime.ToUniversalTime() }).Count -eq 0
}
foreach ($d in @(Get-MpThreatDetection)) {
    if (!$d) { continue }
    $what = "$((Get-MpThreat -ThreatID $d.ThreatID).ThreatName) in $($d.Resources -join ', ')"
    if (BeforeUs $d) { Say "the build machine's own, running before this job: $what" } else { $found = $true; Say "detected: $what" }
}
Done $(if ($found) { 1 } else { 0 })
