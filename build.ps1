# 短信同步 双端 APK 构建脚本（不依赖 Gradle）
# 用法:  .\build.ps1            # 两个都编
#        .\build.ps1 -App sender
# 注意: aapt2 不支持中文路径，所以源码会先同步到 C:\smsbuild 下再编译。

param([string]$App = "both")

$ErrorActionPreference = "Stop"

$SDK   = "C:\Android\Sdk"
$BT    = Join-Path $SDK "build-tools\35.0.0"
$AJ    = Join-Path $SDK "platforms\android-35\android.jar"
$ROOT  = Split-Path -Parent $MyInvocation.MyCommand.Path
$PSRC  = Join-Path $ROOT "app-src"
$PDIST = Join-Path $ROOT "dist"
$KS    = Join-Path $ROOT "keystore\sms.jks"
$KSPWD = "sms12345"
$KSALIAS = "sms"

$WORK  = "C:\smsbuild"
$SRC   = Join-Path $WORK "src"
$BUILD = Join-Path $WORK "build"
$DIST  = Join-Path $WORK "dist"

$JAVAC   = Join-Path $env:JAVA_HOME "bin\javac.exe"
$KEYTOOL = Join-Path $env:JAVA_HOME "bin\keytool.exe"

# ---- 准备 ----
New-Item -ItemType Directory -Force -Path $WORK, $BUILD, $DIST, $PDIST, (Split-Path $KS) | Out-Null
Remove-Item -Recurse -Force $SRC -ErrorAction SilentlyContinue
Copy-Item $PSRC $SRC -Recurse -Force

if (-not (Test-Path $KS)) {
    Write-Host "生成签名密钥..."
    & $KEYTOOL -genkeypair -v -keystore $KS -storetype JKS -storepass $KSPWD -keypass $KSPWD `
        -alias $KSALIAS -keyalg RSA -keysize 2048 -validity 10950 `
        -dname "CN=SmsSync, OU=DIY, O=Local, L=Nanyang, S=Henan, C=CN" 2>&1 | Out-Null
}

function Build-App([string]$name) {
    Write-Host "=== 编译 $name ==="
    $o = Join-Path $BUILD $name
    Remove-Item -Recurse -Force $o -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path $o, "$o\gen", "$o\classes", "$o\dex" | Out-Null

    # 1) 资源编译
    & "$BT\aapt2.exe" compile --dir "$SRC\$name\res" -o "$o\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "aapt2 compile 失败" }

    # 2) 资源链接 + 生成 R.java
    & "$BT\aapt2.exe" link -o "$o\base.apk" -I $AJ `
        --manifest "$SRC\$name\AndroidManifest.xml" `
        "$o\res.zip" --java "$o\gen" `
        --min-sdk-version 23 --target-sdk-version 34 `
        --version-code 2 --version-name "1.2.0"
    if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败" }

    # 3) javac
    $files = @()
    $files += (Get-ChildItem "$SRC\common" -Recurse -Filter *.java).FullName
    $files += (Get-ChildItem "$SRC\$name" -Recurse -Filter *.java).FullName
    $files += (Get-ChildItem "$o\gen" -Recurse -Filter *.java).FullName

    & $JAVAC -encoding UTF-8 -source 8 -target 8 -nowarn -classpath $AJ -d "$o\classes" @files
    if ($LASTEXITCODE -ne 0) { throw "javac 失败" }

    # 4) 转 dex
    $cls = (Get-ChildItem "$o\classes" -Recurse -Filter *.class).FullName
    & "$BT\d8.bat" --min-api 23 --lib $AJ --output "$o\dex" @cls
    if ($LASTEXITCODE -ne 0) { throw "d8 失败" }

    # 5) 把 classes.dex 塞进 apk
    Copy-Item "$o\base.apk" "$o\unsigned.apk" -Force
    $dex = Join-Path $o "dex\classes.dex"
    $zip = [System.IO.Compression.ZipFile]::Open("$o\unsigned.apk", 'Update')
    try {
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, $dex, "classes.dex",
            [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    } finally { $zip.Dispose() }

    # 6) 对齐 + 签名
    & "$BT\zipalign.exe" -f -p 4 "$o\unsigned.apk" "$o\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "zipalign 失败" }

    $outApk = Join-Path $DIST ("smssync-" + $name + ".apk")
    & "$BT\apksigner.bat" sign --ks $KS --ks-pass "pass:$KSPWD" --key-pass "pass:$KSPWD" `
        --ks-key-alias $KSALIAS --out $outApk "$o\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "apksigner 失败" }

    & "$BT\apksigner.bat" verify $outApk
    $size = [math]::Round((Get-Item $outApk).Length / 1KB, 1)
    Write-Host "OK  smssync-$name.apk  ($size KB)"
}

if ($App -eq "both" -or $App -eq "sender")   { Build-App "sender" }
if ($App -eq "both" -or $App -eq "receiver") { Build-App "receiver" }

# 拷回项目目录
Copy-Item "$DIST\*.apk" $PDIST -Force
Write-Host "`n产物: $PDIST"
Get-ChildItem $PDIST -Filter *.apk | Select-Object Name, @{n='KB';e={[math]::Round($_.Length/1KB,1)}}