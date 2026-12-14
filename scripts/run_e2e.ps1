<#
.SYNOPSIS
    Single-command E2E verification runner for Pillion (Ather Rizta S Companion).
.DESCRIPTION
    1. Audits app/build.gradle.kts for zero AndroidX/Material/heavy UI dependencies.
    2. Verifies AndroidManifest.xml declares SEND_SMS and MainActivity.kt guards/requests SEND_SMS.
    3. Runs gradle.bat assembleDebug and checks app-debug.apk size < 1,200,000 bytes.
    4. Runs gradle.bat testDebugUnitTest --tests "com.custom.athercompanion.e2e.*".
#>

$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjectRoot = Split-Path -Parent $ScriptDir
$GradleBat = "C:\Users\omras\.gradle\wrapper\dists\gradle-8.14.3-all\10utluxaxniiv4wxiphsi49nj\gradle-8.14.3\bin\gradle.bat"

if (-not (Test-Path $GradleBat)) {
    Write-Error "Gradle binary not found at: $GradleBat"
    exit 1
}

Push-Location $ProjectRoot
try {
    Write-Host "=== [1/4] Auditing app/build.gradle.kts dependencies ===" -ForegroundColor Cyan
    $GradleFile = Join-Path $ProjectRoot "app\build.gradle.kts"
    if (-not (Test-Path $GradleFile)) {
        throw "Missing $GradleFile"
    }
    $GradleText = Get-Content -Raw -Path $GradleFile

    $ForbiddenDeps = @(
        "androidx\.",
        "com\.google\.android\.material",
        "org\.jetbrains\.compose",
        "androidx\.compose",
        "com\.squareup\.retrofit2",
        "com\.squareup\.okhttp3",
        "com\.google\.code\.gson",
        "com\.google\.android\.gms"
    )
    foreach ($pattern in $ForbiddenDeps) {
        if ($GradleText -match $pattern) {
            throw "Forbidden heavy/AndroidX/Material dependency matched '$pattern' in app/build.gradle.kts"
        }
    }
    if ($GradleText -notmatch "junit:junit:4\.13\.2") {
        throw "Expected testImplementation('junit:junit:4.13.2') in app/build.gradle.kts"
    }
    Write-Host "PASS: app/build.gradle.kts has zero AndroidX/Material/heavy UI dependencies and configures JUnit 4.13.2." -ForegroundColor Green

    Write-Host "=== [2/4] Auditing SEND_SMS manifest declaration & MainActivity guard ===" -ForegroundColor Cyan
    $ManifestFile = Join-Path $ProjectRoot "app\src\main\AndroidManifest.xml"
    $MainActivityFile = Join-Path $ProjectRoot "app\src\main\java\com\custom\athercompanion\MainActivity.kt"
    $ManifestText = Get-Content -Raw -Path $ManifestFile
    $MainActivityText = Get-Content -Raw -Path $MainActivityFile

    if ($ManifestText -notmatch "android\.permission\.SEND_SMS") {
        throw "AndroidManifest.xml does not declare android.permission.SEND_SMS"
    }
    if ($MainActivityText -notmatch "SEND_SMS") {
        throw "MainActivity.kt does not reference/request Manifest.permission.SEND_SMS"
    }
    Write-Host "PASS: SEND_SMS declared in AndroidManifest.xml and requested/guarded in MainActivity.kt." -ForegroundColor Green

    Write-Host "=== [3/4] Building debug APK (assembleDebug) & verifying < 1,200,000 byte ceiling ===" -ForegroundColor Cyan
    & $GradleBat assembleDebug
    if ($LASTEXITCODE -ne 0) {
        throw "gradle assembleDebug failed with exit code $LASTEXITCODE"
    }
    $ApkPath = Join-Path $ProjectRoot "app\build\outputs\apk\debug\app-debug.apk"
    if (-not (Test-Path $ApkPath)) {
        throw "APK not produced at $ApkPath"
    }
    $ApkSize = (Get-Item $ApkPath).Length
    Write-Host "Built APK size: $ApkSize bytes (ceiling: 1,200,000 bytes)"
    if ($ApkSize -ge 1200000) {
        throw "APK size $ApkSize bytes exceeds 1,200,000 byte ceiling!"
    }
    Write-Host "PASS: assembleDebug succeeded and APK size ($ApkSize B) < 1,200,000 B." -ForegroundColor Green

    Write-Host "=== [4/4] Running Opaque-Box E2E Test Suite (Tiers 1-4) ===" -ForegroundColor Cyan
    & $GradleBat testDebugUnitTest --tests "com.custom.athercompanion.e2e.*"
    if ($LASTEXITCODE -ne 0) {
        throw "gradle testDebugUnitTest --tests 'com.custom.athercompanion.e2e.*' failed with exit code $LASTEXITCODE"
    }
    Write-Host "PASS: All E2E tests (com.custom.athercompanion.e2e.*) passed!" -ForegroundColor Green
}
finally {
    Pop-Location
}
