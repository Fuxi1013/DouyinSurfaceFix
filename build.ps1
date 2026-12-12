param(
    [string]$Out = "DouyinSurfaceFix.apk"
)

# Build the LSPosed module APK without Gradle.
# Requires: JDK 17 (JAVA_HOME), Android SDK (ANDROID_HOME / ANDROID_SDK_ROOT)
#           with build-tools (aapt2, d8, zipalign, apksigner) and a platform android.jar.

$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

$jdk = $env:JAVA_HOME
if (-not $jdk -or -not (Test-Path (Join-Path $jdk "bin\javac.exe"))) {
    throw "JAVA_HOME is not set to a JDK 17"
}
$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk -or -not (Test-Path $sdk)) {
    throw "ANDROID_HOME / ANDROID_SDK_ROOT is not set to an Android SDK"
}

$btDir = Get-ChildItem (Join-Path $sdk "build-tools") -Directory -ErrorAction Stop |
    Sort-Object { [version]($_.Name) } -Descending | Select-Object -First 1
$platDir = Get-ChildItem (Join-Path $sdk "platforms") -Directory -ErrorAction Stop |
    Sort-Object Name -Descending | Select-Object -First 1
$androidJar = Join-Path $platDir.FullName "android.jar"
if (-not (Test-Path $androidJar)) { throw "android.jar not found in $($platDir.FullName)" }

$javac = Join-Path $jdk "bin\javac.exe"
$keytool = Join-Path $jdk "bin\keytool.exe"
$d8 = Join-Path $btDir.FullName "d8.bat"
$aapt2 = Join-Path $btDir.FullName "aapt2.exe"
$zipalign = Join-Path $btDir.FullName "zipalign.exe"
$apksigner = Join-Path $btDir.FullName "apksigner.bat"

$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$($btDir.FullName);$env:PATH"

$build = Join-Path $root "build"
Remove-Item -Recurse -Force $build -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $build | Out-Null

# 1. compile module + Xposed API stubs (stubs are compile-only, not packaged)
$srcs = @()
$srcs += Get-ChildItem (Join-Path $root "stubs") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$srcs += Get-ChildItem (Join-Path $root "src") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$argFile = Join-Path $build "sources.txt"
$srcs | ForEach-Object { '"' + ($_ -replace '\\', '\\') + '"' } | Set-Content $argFile -Encoding ascii
Write-Host "javac $($srcs.Count) files"
& $javac -encoding UTF-8 -source 8 -target 8 -nowarn -classpath $androidJar -d (Join-Path $build "classes") "@$argFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

# 2. dex (module classes only)
$modClasses = Get-ChildItem (Join-Path $build "classes\com\fuxi\douyinsurfacefix") -Recurse -Filter *.class |
    ForEach-Object { $_.FullName }
New-Item -ItemType Directory -Force (Join-Path $build "dex") | Out-Null
Write-Host "d8 $($modClasses.Count) classes"
& $d8 --release --min-api 26 --lib $androidJar --output (Join-Path $build "dex") @modClasses
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

# 3. compile resources (recommended Xposed scope array)
$resDir = Join-Path $root "res"
$resZip = Join-Path $build "res.zip"
if (Test-Path $resDir) {
    Write-Host "aapt2 compile"
    & $aapt2 compile --dir $resDir -o $resZip
    if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }
}

# 4. link manifest + assets + resources
$aaptOut = Join-Path $build "base.apk"
Write-Host "aapt2 link"
$linkArgs = @(
    "link", "-o", $aaptOut, "-I", $androidJar,
    "--manifest", (Join-Path $root "AndroidManifest.xml"),
    "-A", (Join-Path $root "assets"),
    "--min-sdk-version", "26", "--target-sdk-version", "30",
    "--version-code", "1", "--version-name", "1.0"
)
if (Test-Path $resZip) { $linkArgs += @("-R", $resZip, "--auto-add-overlay") }
& $aapt2 @linkArgs
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

# 5. add classes.dex
Add-Type -AssemblyName System.IO.Compression.FileSystem | Out-Null
Add-Type -AssemblyName System.IO.Compression | Out-Null
$zip = [System.IO.Compression.ZipFile]::Open($aaptOut, [System.IO.Compression.ZipArchiveMode]::Update)
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
    $zip, (Join-Path $build "dex\classes.dex"), "classes.dex",
    [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
$zip.Dispose()

# 6. align + sign
$aligned = Join-Path $build "aligned.apk"
& $zipalign -f 4 $aaptOut $aligned
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$ks = Join-Path $root "debug.keystore"
if (-not (Test-Path $ks)) {
    & $keytool -genkeypair -keystore $ks -storepass android -keypass android `
        -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" `
        -keyalg RSA -keysize 2048 -validity 10000 2>&1 | Out-Null
}
$final = Join-Path $root $Out
& $apksigner sign --ks $ks --ks-pass pass:android --key-pass pass:android `
    --ks-key-alias androiddebugkey --out $final $aligned
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

& $apksigner verify --print-certs $final | Select-Object -First 3
Write-Host "built: $final"
