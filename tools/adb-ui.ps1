# ADB 界面小工具：dump / 找文字 / 点文字
$script:ADB = "C:\Android\Sdk\platform-tools\adb.exe"

function Dump-Ui([string]$s) {
    & $script:ADB -s $s shell input keyevent KEYCODE_WAKEUP 2>&1 | Out-Null
    & $script:ADB -s $s shell rm -f /sdcard/ui.xml 2>&1 | Out-Null
    & $script:ADB -s $s shell uiautomator dump /sdcard/ui.xml 2>&1 | Out-Null
    $tmp = Join-Path $env:TEMP ("ui_" + ($s -replace '[^0-9a-zA-Z]', '') + ".xml")
    Remove-Item $tmp -ErrorAction SilentlyContinue
    & $script:ADB -s $s pull /sdcard/ui.xml $tmp 2>&1 | Out-Null
    if (-not (Test-Path $tmp)) { return $null }
    try { return [xml](Get-Content $tmp -Raw -Encoding UTF8) } catch { return $null }
}

function Get-Texts([string]$s) {
    $d = Dump-Ui $s
    if (-not $d) { return @() }
    $out = @()
    foreach ($n in $d.SelectNodes("//node")) {
        $t = $n.GetAttribute("text")
        if ($t) { $out += $t }
    }
    return $out
}

function Tap-Text([string]$s, [string]$t) {
    $d = Dump-Ui $s
    if (-not $d) { return "DUMP-FAIL: $t" }
    foreach ($n in $d.SelectNodes("//node")) {
        $tx = $n.GetAttribute("text")
        $cd = $n.GetAttribute("content-desc")
        $hit = ($tx -and $tx.Contains($t)) -or ($cd -and $cd.Contains($t))
        if ($hit) {
            $b = $n.GetAttribute("bounds")
            if ($b -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
                $x = [int](([int]$matches[1] + [int]$matches[3]) / 2)
                $y = [int](([int]$matches[2] + [int]$matches[4]) / 2)
                & $script:ADB -s $s shell input tap $x $y
                Start-Sleep -Milliseconds 600
                return "TAP  $t -> ($x,$y)"
            }
        }
    }
    return "MISS $t"
}

function Has-Text([string]$s, [string]$t) {
    return ((Get-Texts $s) -join "|").Contains($t)
}

function Shot-Ui([string]$s, [string]$path) {
    & $script:ADB -s $s exec-out screencap -p > $path
}