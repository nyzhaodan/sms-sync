# 从接收端拉取最新验证码（给 AI / 脚本用）
# 用法:
#   .\get-otp.ps1 -Host 192.168.1.56
#   .\get-otp.ps1 -Host 192.168.1.56 -Within 600 -Quiet

param(
    [string]$Host = "192.168.1.56",
    [int]$Port = 8765,
    [int]$Within = 300,      # 只看最近多少秒
    [string]$Kw = "",
    [switch]$Quiet
)

$url = "http://${Host}:${Port}/api/latest?within=$Within"
if ($Kw) { $url += "&kw=" + [uri]::EscapeDataString($Kw) }

try {
    $r = Invoke-RestMethod -Uri $url -TimeoutSec 5
} catch {
    if (-not $Quiet) { Write-Host "连不上 $Host`:$Port —— 检查是否同一局域网、服务是否启动" -ForegroundColor Red }
    exit 1
}

if (-not $r.found) {
    if (-not $Quiet) { Write-Host "最近 $Within 秒内没有验证码" -ForegroundColor Yellow }
    exit 2
}

if (-not $Quiet) {
    Write-Host ("验证码: {0}" -f $r.code) -ForegroundColor Green
    Write-Host ("来源  : {0}" -f $r.addr)
    Write-Host ("时间  : {0}" -f ([DateTimeOffset]::FromUnixTimeMilliseconds($r.ts).LocalDateTime))
    Write-Host ("正文  : {0}" -f $r.body)
} else {
    Write-Output $r.code
}