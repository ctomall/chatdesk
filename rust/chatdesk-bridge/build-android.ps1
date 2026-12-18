param(
    [string[]]$Abis = @("arm64-v8a", "x86_64"),
    [string]$OutDir = "",
    [switch]$Offline
)

$ErrorActionPreference = "Stop"
$CrateDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$CargoBin = Join-Path $env:USERPROFILE ".cargo\bin"
$Cargo = Join-Path $CargoBin "cargo.exe"
if (-not (Test-Path $Cargo)) { throw "cargo not found at $Cargo" }

$Ndk = if ($env:ANDROID_NDK_HOME) { $env:ANDROID_NDK_HOME } else {
    $roots = @("E:\dev\android-sdk\ndk", "$env:ANDROID_HOME\ndk", "$env:LOCALAPPDATA\Android\Sdk\ndk") | Where-Object { $_ -and (Test-Path $_) }
    $roots | ForEach-Object { Get-ChildItem $_ -Directory | Sort-Object Name -Descending } | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $Ndk -or -not (Test-Path $Ndk)) { throw "Android NDK not found; set ANDROID_NDK_HOME" }
$NdkBin = Join-Path $Ndk "toolchains\llvm\prebuilt\windows-x86_64\bin"
if (-not (Test-Path $NdkBin)) { throw "NDK llvm toolchain not found at $NdkBin" }

$TargetDir = if ($env:CARGO_TARGET_DIR) { $env:CARGO_TARGET_DIR } else { "E:\dev\glassx-rust-target" }
New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null

# Host proc-macros/build scripts need a working Windows GNU linker. The MSYS2 MinGW
# toolchain provides crt/runtime objects that the minimal Rust self-contained bundle omits.
$Msys = "C:\msys64\mingw64\bin"
$env:PATH = "$Msys;$TargetDir\host-tools;$CargoBin;$NdkBin;$env:PATH"
$env:RUSTUP_TOOLCHAIN = "1.100.0-x86_64-pc-windows-gnu"
$env:CARGO_TARGET_DIR = $TargetDir
$env:ANDROID_NDK_HOME = $Ndk
$env:CARGO_TARGET_X86_64_PC_WINDOWS_GNU_LINKER = "$Msys\x86_64-w64-mingw32-gcc.exe"
$env:CC_x86_64_pc_windows_gnu = "$Msys\x86_64-w64-mingw32-gcc.exe"
$env:AR_x86_64_pc_windows_gnu = "$Msys\x86_64-w64-mingw32-ar.exe"
$env:AR_aarch64_linux_android = "$NdkBin\llvm-ar.exe"
$env:RANLIB_aarch64_linux_android = "$NdkBin\llvm-ranlib.exe"
$env:CC_aarch64_linux_android = "$NdkBin\aarch64-linux-android26-clang.cmd"
$env:CXX_aarch64_linux_android = "$NdkBin\aarch64-linux-android26-clang++.cmd"
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = "$NdkBin\aarch64-linux-android26-clang.cmd"
$env:AR_x86_64_linux_android = "$NdkBin\llvm-ar.exe"
$env:RANLIB_x86_64_linux_android = "$NdkBin\llvm-ranlib.exe"
$env:CC_x86_64_linux_android = "$NdkBin\x86_64-linux-android26-clang.cmd"
$env:CXX_x86_64_linux_android = "$NdkBin\x86_64-linux-android26-clang++.cmd"
$env:CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER = "$NdkBin\x86_64-linux-android26-clang.cmd"

$Map = @{
    "arm64-v8a" = "aarch64-linux-android"
    "x86_64" = "x86_64-linux-android"
}
Push-Location $CrateDir
try {
    foreach ($Abi in $Abis) {
        if (-not $Map.ContainsKey($Abi)) { throw "Unsupported ABI: $Abi (supported: arm64-v8a, x86_64)" }
        $Target = $Map[$Abi]
        $Args = @("build", "--release", "--target", $Target)
        if ($Offline) { $Args += "--offline" }
        & $Cargo @Args
        if ($LASTEXITCODE -ne 0) { throw "cargo build failed for $Target" }
        $So = Join-Path $TargetDir "$Target\release\libchatdesk_bridge.so"
        if (-not (Test-Path $So)) { throw "built library missing: $So" }
        $Hash = (Get-FileHash $So -Algorithm SHA256).Hash.ToLower()
        Write-Host "$Abi -> $So ($((Get-Item $So).Length) bytes, sha256=$Hash)"
        if ($OutDir) {
            $dest = Join-Path $OutDir $Abi
            New-Item -ItemType Directory -Force -Path $dest | Out-Null
            Copy-Item -Force $So (Join-Path $dest "libchatdesk_bridge.so")
        }
    }
} finally {
    Pop-Location
}
