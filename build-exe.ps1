param(
    [switch]$Installer
)

$ErrorActionPreference = "Stop"
$ProjectDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectDir

$JavaHome = "C:\Program Files\Java\jdk-27.0.1.1"
$env:JAVA_HOME = $JavaHome
$env:MAVEN_OPTS = "-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT"

$MvnCmd = "C:\Users\MasayoshiKamada\.gemini\antigravity\scratch\tools\apache-maven-3.9.9\bin\mvn.cmd"
$LocalRepo = "C:\Users\MasayoshiKamada\.gemini\antigravity\scratch\tools\.m2"
$JpackageExe = Join-Path $JavaHome "bin\jpackage.exe"

Write-Host "[1/2] Building with Maven..."
& $MvnCmd "-Dmaven.repo.local=$LocalRepo" clean package
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$DistDir = Join-Path $ProjectDir "target\dist"
if (Test-Path $DistDir) {
    Remove-Item -Recurse -Force $DistDir
}
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

$PackageType = if ($Installer) { "exe" } else { "app-image" }
Write-Host "[2/2] Packaging ($PackageType) with jpackage..."

$JpackageArgs = @(
    "--type", $PackageType,
    "--name", "VoiceScreenshot",
    "--app-version", "1.0.0",
    "--input", "target\jpackage-input",
    "--main-jar", "voice-screenshot-1.0.0.jar",
    "--main-class", "com.voicescreenshot.Main",
    "--dest", "target\dist",
    "--app-content", "app-resources\model",
    "--java-options", "--enable-native-access=ALL-UNNAMED",
    "--java-options", "-Djna.encoding=UTF-8"
)

if ($Installer) {
    $JpackageArgs += @("--win-dir-chooser", "--win-menu", "--win-shortcut")
}

& $JpackageExe @JpackageArgs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "Done! Output directory: $DistDir"
