param(
    [string]$Sdk = "$PSScriptRoot\.sdk",
    [string]$Tools,
    [string]$Platform,
    [ValidatePattern('^[a-zA-Z0-9_.-]+\.apk$')]
    [string]$ApkName = 'ShiguangLin.apk'
)
$ErrorActionPreference = "Stop"
Set-Location -LiteralPath $PSScriptRoot
if (!(Test-Path -LiteralPath $Sdk) -and !$PSBoundParameters.ContainsKey("Sdk")) {
    $Sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
}
if (!$Tools) {
    $Tools = if (Test-Path -LiteralPath "$Sdk\android-15\aapt2.exe") { "$Sdk\android-15" } else { "$Sdk\build-tools\35.0.0" }
}
if (!$Platform) {
    $Platform = if (Test-Path -LiteralPath "$Sdk\android-35\android.jar") { "$Sdk\android-35\android.jar" } else { "$Sdk\platforms\android-35\android.jar" }
}
if (!(Test-Path -LiteralPath "$env:JAVA_HOME\bin\javac.exe")) {throw 'Set JAVA_HOME to your JDK 17 or 21 installation.'}
if (!(Test-Path -LiteralPath "$Tools\aapt2.exe")) {throw "Missing Android Build Tools at $Tools. Use -Sdk or -Tools."}
if (!(Test-Path -LiteralPath $Platform)) {throw "Missing Android platform JAR at $Platform. Use -Sdk or -Platform."}
# aapt2 on Windows can warn when stat() sees non-ASCII absolute paths.
if ([IO.Path]::GetPathRoot((Resolve-Path -LiteralPath $Platform).Path) -eq [IO.Path]::GetPathRoot($PSScriptRoot)) {
    $Platform = Resolve-Path -LiteralPath $Platform -Relative
}
function Invoke-BuildTool([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program returned $LASTEXITCODE" }
}
$javahome = $env:JAVA_HOME
$java = "$javahome\bin\java.exe"
$signer = "$Tools\lib\apksigner.jar"
$bin = (New-Item -ItemType Directory -Force -Path "build\$([Guid]::NewGuid().ToString('N'))").FullName
New-Item -ItemType Directory -Path "$bin\classes","$bin\gen","dist" -Force | Out-Null
Invoke-BuildTool "$Tools\aapt2.exe" @('compile','--dir','res','-o',"$bin\res.zip")
Invoke-BuildTool "$Tools\aapt2.exe" @('link','-o',"$bin\base.apk",'-I',$Platform,'--manifest','AndroidManifest.xml','--java',"$bin\gen",'--min-sdk-version','26','--target-sdk-version','35','-0','ogg',"$bin\res.zip")
$sources = @(Get-ChildItem -Path src,"$bin\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
Invoke-BuildTool "$javahome\bin\javac.exe" (@('--release','8','-encoding','UTF-8','-cp',$Platform,'-d',"$bin\classes") + $sources)
Invoke-BuildTool "$javahome\bin\jar.exe" @('cf',"$bin\classes.jar",'-C',"$bin\classes",'.')
Invoke-BuildTool $java @('-cp',"$Tools\lib\d8.jar",'com.android.tools.r8.D8','--release','--min-api','26','--lib',$Platform,'--output',$bin,"$bin\classes.jar")
Invoke-BuildTool "$javahome\bin\jar.exe" @('uf',"$bin\base.apk",'-C',$bin,'classes.dex')
Invoke-BuildTool "$Tools\zipalign.exe" @('-f','4',"$bin\base.apk","$bin\aligned.apk")
$store = "$PSScriptRoot\local-signing.p12"
$pass = "$PSScriptRoot\local-signing.pass"
if (!(Test-Path -LiteralPath $store)) {
    $bytes = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    [IO.File]::WriteAllText($pass,[Convert]::ToBase64String($bytes))
    Invoke-BuildTool "$javahome\bin\keytool.exe" @('-genkeypair','-alias','grove','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Local Grove','-keystore',$store,'-storetype','PKCS12','-storepass:file',$pass)
}
$apk = Join-Path 'dist' $ApkName
Invoke-BuildTool $java @('-jar',$signer,'sign','--ks',$store,'--ks-pass',"file:$pass",'--v4-signing-enabled','false','--out',$apk,"$bin\aligned.apk")
Invoke-BuildTool $java @('-jar',$signer,'verify','--verbose',$apk)
Get-FileHash -LiteralPath $apk -Algorithm SHA256 | Format-List
