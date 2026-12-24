# Which Java starts Siren sooner (docs/PC_FOUNDATION_PLAN.md, F1): the one in the folder with its class archive, or the machine's
# Java 25 with an AOT cache made here. Only measured; nothing of it is handed over.
#   pwsh desktop/java-check.ps1 -Siren <folder> -Java <a Java 25> -In <folder to do it in> -Out <folder for what it says>
param([Parameter(Mandatory)][string]$Siren, [Parameter(Mandatory)][string]$Java, [Parameter(Mandatory)][string]$In, [Parameter(Mandatory)][string]$Out)
$ErrorActionPreference = "Stop"
$lines = [System.Collections.Generic.List[string]]::new()
function Say($s) { $lines.Add("$s"); Write-Host $s; $lines | Set-Content -Encoding utf8 "$Out\java.txt" }
trap { Say "stopped: $_"; exit 0 }
Copy-Item -Recurse $Siren $In
Set-Location $In
# (the date the archive knows them by: PcPlace.dated)
Get-ChildItem app -Filter *.jar | ForEach-Object { $_.LastWriteTimeUtc = [datetime]::new(2020, 1, 1, 0, 0, 0, [DateTimeKind]::Utc) }
$plain = Get-Content app\siren.args | Where-Object { $_ -notlike "*SharedArchiveFile=*" }
$plain | Set-Content app\plain.args
$own = "$In\runtime\bin\javaw.exe"; $new = "$Java\bin\javaw.exe"; $open = "--enable-native-access=ALL-UNNAMED"
Say ((& "$Java\bin\java.exe" -version 2>&1 | Select-Object -First 2) -join "; ")
function Tour($java, $folder, $given) {
    mkdir $folder | Out-Null
    $p = Start-Process -PassThru -WorkingDirectory $In $java -ArgumentList (@($given) + @("--tour", "`"$folder`""))
    # (making the cache is part of its end)
    if (!$p.WaitForExit(240000)) { $p | Stop-Process -Force; throw "$folder did not end" }
}
Tour $new "$In\t0" @("-XX:AOTCacheOutput=app\siren.aot", $open, "@app\plain.args")
Say ("the cache: {0:n0} MB; the archive: {1:n0} MB" -f ((Get-Item app\siren.aot).Length / 1MB), ((Get-Item app\siren.jsa).Length / 1MB))
$ways = [ordered]@{ "21 and its archive" = @($own, "@app\siren.args"); "25 and its cache" = @($new, "-XX:AOTCache=app\siren.aot", $open, "@app\plain.args"); "25 alone" = @($new, $open, "@app\plain.args") }
foreach ($i in 1..5) { foreach ($way in $ways.Keys) {
    $folder = "$In\t$i $($way.Replace(' ', '_'))".Replace(' ', '_')
    Tour $ways[$way][0] $folder ($ways[$way] | Select-Object -Skip 1)
    # (the first of each reads its files into Windows' memory)
    Say "$way, $i`: $(Get-Content "$folder\start.txt" -Raw)"
} }
exit 0
