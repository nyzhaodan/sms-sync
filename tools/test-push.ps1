# 模拟发送端推一条短信过去（排查用，不需要发送端手机）
# 注意: 如果接收端设了配对密钥，本脚本的明文会被拒绝——去接收端把密钥清空再用。
# 用法: .\test-push.ps1 -Host 192.168.1.56

param(
    [string]$Host = "192.168.1.56",
    [int]$Port = 8765,
    [string]$Text = "【测试】您的验证码 135790，5分钟内有效。"
)

$id = [guid]::NewGuid().ToString("N")
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()

$obj = @{
    id   = $id
    addr = "10086"
    ts   = $ts
    body = $Text
}
$json = $obj | ConvertTo-Json -Compress
$bytes = [System.Text.Encoding]::UTF8.GetBytes($json)

$url = "http://${Host}:${Port}/api/push"
Write-Host "POST $url"
try {
    $r = Invoke-WebRequest -Uri $url -Method POST -Body $bytes `
            -ContentType "application/json; charset=utf-8" -UseBasicParsing -TimeoutSec 6
    Write-Host $r.Content -ForegroundColor Green
} catch {
    Write-Host "推送失败: $_" -ForegroundColor Red
}