$ErrorActionPreference = 'Stop'

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$ciel = Split-Path $repo -Parent
$version = '1.32.0'
$commit = 'fab30a46491a40f5e4c968b80e8a59acbbb91b53'
$work = if ($env:ORT_WORK) { $env:ORT_WORK } else { Join-Path $ciel 'work\onnxruntime' }
$source = Join-Path $work 'src'
$python = if ($env:PYTHON) { $env:PYTHON } else { Join-Path $ciel 'tools\python313\python.exe' }
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $ciel 'android-sdk' }
$ndk = if ($env:ANDROID_NDK_HOME) { $env:ANDROID_NDK_HOME } else { Join-Path $sdk 'ndk\30.0.16248370' }
$cmake = if ($env:CMAKE) { $env:CMAKE } else { Join-Path $sdk 'cmake\4.1.2\bin\cmake.exe' }
$cmakeBin = Split-Path $cmake -Parent
$pythonPackages = Join-Path $work 'pydeps'
$cielPrefix = [System.IO.Path]::GetFullPath($ciel).TrimEnd('\') + '\'
function Assert-CielPath([string]$path) {
    $fullPath = [System.IO.Path]::GetFullPath($path)
    if (-not $fullPath.StartsWith($cielPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Path must stay under the Ciel folder: $fullPath"
    }
}
Assert-CielPath $work
Assert-CielPath $source
Assert-CielPath $pythonPackages
Assert-CielPath (Join-Path $work 'aar')
Assert-CielPath (Join-Path $repo "app\libs\onnxruntime-android-$version-automix.aar")
$env:PIP_CACHE_DIR = Join-Path $ciel 'tools\pip-cache'
$env:PYTHONPATH = $pythonPackages
$env:ANDROID_HOME = $sdk
$env:ANDROID_NDK_HOME = $ndk
$env:PATH = "$cmakeBin;$(Split-Path $python -Parent);$env:PATH"

New-Item -ItemType Directory -Path $work,$pythonPackages,(Join-Path $ciel 'tools\pip-cache') -Force | Out-Null
if (-not (Test-Path $source)) {
    git -c core.longpaths=true clone --depth 1 --branch "v$version" https://github.com/microsoft/onnxruntime $source
    if ($LASTEXITCODE -ne 0) { throw "Could not clone ONNX Runtime v$version" }
}
$actualCommit = (git -C $source rev-parse HEAD).Trim()
if ($actualCommit -ne $commit) { throw "Expected ONNX Runtime $commit, found $actualCommit in $source" }

& $python -m pip install --disable-pip-version-check --target $pythonPackages flatbuffers
if ($LASTEXITCODE -ne 0) { throw 'Could not install the ONNX operator-config dependency.' }

$abis = @('arm64-v8a','armeabi-v7a','x86_64')
$jobs = if ($env:JOBS) { [int]$env:JOBS } else { [Math]::Min([Environment]::ProcessorCount, 8) }
foreach ($abi in $abis) {
    $arguments = @(
        (Join-Path $source 'tools\ci_build\build.py'),
        '--build_dir', (Join-Path $work "out\$abi"),
        '--config', 'Release', '--update', '--build', '--parallel', "$jobs",
        '--skip_tests', '--skip_submodule_sync', '--android', '--android_abi', $abi,
        '--android_api', '24', '--android_sdk_path', $sdk, '--android_ndk_path', $ndk,
        '--cmake_generator', 'Ninja', '--cmake_path', $cmake,
        '--build_shared_lib', '--enable_lto', '--use_nnapi',
        '--include_ops_by_config', (Join-Path $PSScriptRoot 'required_operators.config'),
        '--cmake_extra_defines', 'onnxruntime_BUILD_UNIT_TESTS=OFF'
    )
    & $python @arguments
    if ($LASTEXITCODE -ne 0) { throw "ONNX Runtime build failed for $abi ($LASTEXITCODE)." }
}

$aarDir = Join-Path $work 'aar'
$officialAar = Join-Path $work 'official.aar'
$officialUrl = "https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/$version/onnxruntime-android-$version.aar"
Invoke-WebRequest -Uri $officialUrl -OutFile $officialAar
if (Test-Path -LiteralPath $aarDir) {
    $resolvedAarDir = (Resolve-Path -LiteralPath $aarDir).Path
    Assert-CielPath $resolvedAarDir
    Remove-Item -LiteralPath $resolvedAarDir -Recurse -Force
}
New-Item -ItemType Directory -Path $aarDir | Out-Null
# Windows PowerShell 5.1's Expand-Archive refuses the .aar extension.
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::ExtractToDirectory($officialAar, $aarDir)

$ndkBin = Join-Path $ndk 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$readelf = Join-Path $ndkBin 'llvm-readelf.exe'
$strip = Join-Path $ndkBin 'llvm-strip.exe'
foreach ($abi in @((Get-ChildItem (Join-Path $aarDir 'jni') -Directory).Name)) {
    if ($abi -notin $abis) {
        Remove-Item -LiteralPath (Join-Path (Join-Path $aarDir 'jni') $abi) -Recurse -Force
    }
}
foreach ($abi in $abis) {
    $runtime = Join-Path $work "out\$abi\Release\libonnxruntime.so"
    if (-not (Test-Path $runtime)) { throw "Missing reduced runtime for ${abi}: $runtime" }
    $destination = Join-Path $aarDir "jni\$abi\libonnxruntime.so"
    Copy-Item -LiteralPath $runtime -Destination $destination -Force
    & $strip --strip-unneeded $destination
    if ($LASTEXITCODE -ne 0) { throw "Could not strip ONNX Runtime for $abi." }

    $jni = Join-Path $aarDir "jni\$abi\libonnxruntime4j_jni.so"
    $needed = @(& $readelf --dyn-syms -W $jni | Where-Object { $_ -match '\sUND\s' } | ForEach-Object { ($_ -split '\s+')[-1] -replace '@.*$','' } | Where-Object { $_ -match '^(Ort|OrtSessionOptions)' } | Sort-Object -Unique)
    $exported = @(& $readelf --dyn-syms -W $destination | Where-Object { $_ -notmatch '\sUND\s' } | ForEach-Object { ($_ -split '\s+')[-1] -replace '@.*$','' } | Sort-Object -Unique)
    $missing = @($needed | Where-Object { $_ -notin $exported })
    if ($missing.Count -gt 0) { throw "$abi reduced runtime lacks JNI symbols: $($missing -join ', ')" }
}

$output = Join-Path $repo "app\libs\onnxruntime-android-$version-automix.aar"
if (Test-Path $output) { Remove-Item -LiteralPath $output -Force }
[System.IO.Compression.ZipFile]::CreateFromDirectory($aarDir, $output)
Get-Item $output | Select-Object FullName,Length
