# Windows' own letters, for the ones in LettersRig.kt to be laid beside: the same lines at the same sizes, by GDI (what Explorer
# and most programs show, ClearType) and by DirectWrite as WPF uses it, in grey. Pictures go into $Out.
param([Parameter(Mandatory)][string]$Out)
Add-Type -AssemblyName System.Drawing, System.Windows.Forms, PresentationCore, PresentationFramework, WindowsBase
$lines = @(
    @("Blinding Lights, After Hours, 3:20  Il1 rn 0O8", 14, $false, "Segoe UI Variable Text"), @("밤편지 오늘부터 우리는 꽃갈피 둘", 14, $false, "Malgun Gothic"), @("夜に駆ける 遠い日の歌 きらり", 14, $false, "Yu Gothic UI"),
    @("The Weeknd · 아이유 · 米津玄師 · 周杰倫", 12, $false, "Segoe UI Variable Text"), @("Recently played 최근 재생한 음악", 18, $true, "Segoe UI Variable Text"), @("Home 홈 ホーム", 28, $true, "Segoe UI Variable Text"))
"fonts here: " + ((New-Object System.Drawing.Text.InstalledFontCollection).Families.Name | Where-Object { $_ -match "Segoe UI|Malgun|Yu Gothic|YaHei|JhengHei" } | Join-String -Separator ", ") | Set-Content -Encoding utf8 "$Out\letters_fonts.txt"
foreach ($scale in 1.0, 1.25, 1.5) {
    $name = [int]($scale * 100)
    $b = [System.Drawing.Bitmap]::new(960, 330); $g = [System.Drawing.Graphics]::FromImage($b)
    foreach ($side in 0, 1) {
        $back = if ($side) { [System.Drawing.Color]::FromArgb(23, 23, 26) } else { [System.Drawing.Color]::FromArgb(247, 247, 248) }
        $fore = if ($side) { [System.Drawing.Color]::FromArgb(242, 242, 244) } else { [System.Drawing.Color]::FromArgb(23, 23, 26) }
        $g.FillRectangle([System.Drawing.SolidBrush]::new($back), $side * 480, 0, 480, 330)
        $y = 8
        foreach ($l in $lines) {
            $f = [System.Drawing.Font]::new($l[3], [float]($l[1] * $scale), $(if ($l[2]) { [System.Drawing.FontStyle]::Bold } else { [System.Drawing.FontStyle]::Regular }), [System.Drawing.GraphicsUnit]::Pixel)
            [System.Windows.Forms.TextRenderer]::DrawText($g, $l[0], $f, [System.Drawing.Point]::new($side * 480 + 12, $y), $fore, $back, [System.Windows.Forms.TextFormatFlags]::NoPrefix)
            $y += [int]($l[1] * $scale * 1.5)
        }
    }
    $b.Save("$Out\windows_gdi_$name.png"); $g.Dispose(); $b.Dispose()
    $v = [System.Windows.Media.DrawingVisual]::new(); [System.Windows.Media.TextOptions]::SetTextFormattingMode($v, [System.Windows.Media.TextFormattingMode]::Display); $c = $v.RenderOpen()
    foreach ($side in 0, 1) {
        $back = if ($side) { [System.Windows.Media.Color]::FromRgb(23, 23, 26) } else { [System.Windows.Media.Color]::FromRgb(247, 247, 248) }
        $fore = if ($side) { [System.Windows.Media.Color]::FromRgb(242, 242, 244) } else { [System.Windows.Media.Color]::FromRgb(23, 23, 26) }
        $c.DrawRectangle([System.Windows.Media.SolidColorBrush]::new($back), $null, [System.Windows.Rect]::new($side * 480, 0, 480, 330))
        $y = 8
        foreach ($l in $lines) {
            $face = [System.Windows.Media.Typeface]::new([System.Windows.Media.FontFamily]::new($l[3]), [System.Windows.FontStyles]::Normal, $(if ($l[2]) { [System.Windows.FontWeights]::Bold } else { [System.Windows.FontWeights]::Normal }), [System.Windows.FontStretches]::Normal)
            $t = [System.Windows.Media.FormattedText]::new($l[0], [Globalization.CultureInfo]::InvariantCulture, [System.Windows.FlowDirection]::LeftToRight, $face, $l[1] * $scale, [System.Windows.Media.SolidColorBrush]::new($fore), $null, [System.Windows.Media.TextFormattingMode]::Display, 1.0)
            $c.DrawText($t, [System.Windows.Point]::new($side * 480 + 12, $y)); $y += [int]($l[1] * $scale * 1.5)
        }
    }
    $c.Close()
    $r = [System.Windows.Media.Imaging.RenderTargetBitmap]::new(960, 330, 96, 96, [System.Windows.Media.PixelFormats]::Pbgra32); $r.Render($v)
    $e = [System.Windows.Media.Imaging.PngBitmapEncoder]::new(); $e.Frames.Add([System.Windows.Media.Imaging.BitmapFrame]::Create($r))
    $s = [IO.File]::Create("$Out\windows_grey_$name.png"); $e.Save($s); $s.Close()
}
