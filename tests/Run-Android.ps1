# Offline checks for the native Android app. No signing key or connected phone needed.
param(
    [ValidateRange(1, 100)][int]$Rounds = 1,
    [string]$Sdk,
    [string]$Robolectric = 'build/robo'
)
$ErrorActionPreference = 'Stop'
function Invoke-TestTool([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program failed with exit code $LASTEXITCODE" }
}
Push-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
try {
    if (!$Sdk) {
        $Sdk = if (Test-Path -LiteralPath '.sdk') { '.sdk' } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA/Android/Sdk" }
    }
    $platform = if (Test-Path -LiteralPath "$Sdk/android-35/android.jar") { "$Sdk/android-35/android.jar" } else { "$Sdk/platforms/android-35/android.jar" }
    $aapt = if (Test-Path -LiteralPath "$Sdk/android-15/aapt2.exe") { "$Sdk/android-15/aapt2.exe" } else { "$Sdk/build-tools/35.0.0/aapt2.exe" }
    $java = "$env:JAVA_HOME/bin/java.exe"
    $javac = "$env:JAVA_HOME/bin/javac.exe"
    foreach ($file in @($platform, $aapt, $java, $javac, "$Robolectric/libs/junit-4.13.2.jar", "$Robolectric/libs/robolectric-4.14.1.jar", "$Robolectric/sdk/android-all-instrumented-15-robolectric-12650502-i7.jar")) {
        if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing $file. See docs/BUILD.md#android-tests" }
    }
    $out = 'build/test-' + [Guid]::NewGuid().ToString('N')
    New-Item -ItemType Directory -Path "$out/classes", "$out/gen", "$out/dependencies" -Force | Out-Null
    # AndroidX test dependencies can be distributed as AARs. Extract only their bytecode.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    foreach ($aar in Get-ChildItem -LiteralPath "$Robolectric/libs" -Filter '*.aar') {
        if (Test-Path -LiteralPath ([IO.Path]::ChangeExtension($aar.FullName, 'jar'))) { continue }
        $zip = [IO.Compression.ZipFile]::OpenRead($aar.FullName)
        try {
            $jar = Join-Path (Resolve-Path -LiteralPath "$out/dependencies").Path ($aar.BaseName + '.jar')
            [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'), $jar)
        } finally { $zip.Dispose() }
    }
    Invoke-TestTool $aapt @('compile', '--dir', 'res', '-o', "$out/res.zip")
    Invoke-TestTool $aapt @('link', '-o', "$out/base.apk", '-I', $platform, '--manifest', 'AndroidManifest.xml', '--java', "$out/gen", "$out/res.zip")
    $sources = @(Get-ChildItem -Path 'src', "$out/gen" -Recurse -Filter '*.java' | ForEach-Object FullName)
    $plain = @(Get-ChildItem -LiteralPath 'tests' -File -Filter '*Test.java')
    $android = @(Get-ChildItem -LiteralPath 'tests/android' -File -Filter '*Test.java')
    if (!$plain.Count -or !$android.Count) { throw 'No tests discovered' }
    $classpath = "$out/classes;$Robolectric/libs/*;$Robolectric/sdk/*;$out/dependencies/*"
    # Compile app code against the public SDK first. Robolectric also contains hidden Android APIs.
    Invoke-TestTool $javac (@('--release', '8', '-proc:none', '-encoding', 'UTF-8', '-cp', $platform, '-d', "$out/classes") + $sources)
    Invoke-TestTool $javac (@('-proc:none', '-encoding', 'UTF-8', '-cp', "$platform;$classpath", '-d', "$out/classes") + $plain.FullName + $android.FullName)
    $package = 'app.shiguanglin.local.'
    $junit = @('--add-opens=java.base/java.io=ALL-UNNAMED', '-Dfile.encoding=UTF-8', '-Drobolectric.offline=true', "-Drobolectric.dependency.dir=$Robolectric/sdk", '-cp', $classpath, 'org.junit.runner.JUnitCore')
    $cases = @($android | ForEach-Object { $package + $_.BaseName })
    for ($i = 1; $i -le $Rounds; $i++) {
        Write-Output "Round $i of $Rounds"
        foreach ($test in $plain) { Invoke-TestTool $java @('-Dfile.encoding=UTF-8', '-cp', "$out/classes", ($package + $test.BaseName)) }
        Invoke-TestTool $java ($junit + $cases)
    }
} finally { Pop-Location }
