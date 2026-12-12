# Builds libgifski_jni.so for every ABI into app/src/main/jniLibs.
# Needs: rustup, the Android targets, cargo-ndk, and the Android NDK (ANDROID_NDK_HOME or the SDK's ndk/).
$root = Split-Path $PSScriptRoot -Parent
if (-not $env:ANDROID_NDK_HOME) {
    $ndk = Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\ndk" -Directory | Sort-Object Name | Select-Object -Last 1
    $env:ANDROID_NDK_HOME = $ndk.FullName
}
Push-Location "$PSScriptRoot\gifski-jni"
try {
    cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -P 29 -o "$root\app\src\main\jniLibs" build --release
    if ($LASTEXITCODE -ne 0) { throw "cargo ndk failed ($LASTEXITCODE)" }
    # gifski is itself a cdylib, so cargo-ndk copies libgifski.so too; the app only loads libgifski_jni.so.
    Remove-Item "$root\app\src\main\jniLibs\*\libgifski.so" -ErrorAction SilentlyContinue
} finally {
    Pop-Location
}
