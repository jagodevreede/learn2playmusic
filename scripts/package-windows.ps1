# Build a self-contained Windows app image and ZIP with jpackage.
# Run from PowerShell with JDK 25+ on PATH (which includes jpackage) and Maven.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $RootDir

$AppName = 'Learn2PlayMusic'
$AppVersion = if ($env:APP_VERSION) { $env:APP_VERSION } else { '1.0.0' }
$ArtifactVersion = if ($env:ARTIFACT_VERSION) { $env:ARTIFACT_VERSION } else { $AppVersion }
$SkipTests = ($env:SKIP_TESTS -eq '1')
$SkipArchive = ($env:SKIP_ARCHIVE -eq '1') -or ($env:SKIP_DMG -eq '1')

if ([System.Environment]::OSVersion.Platform -ne [System.PlatformID]::Win32NT) {
  throw 'scripts/package-windows.ps1 must be run on Windows.'
}
foreach ($tool in @('mvn', 'java', 'jpackage', 'jar')) {
  if (-not (Get-Command -Name $tool -ErrorAction SilentlyContinue)) {
    throw "'$tool' is required (use JDK 25+, which includes jpackage)."
  }
}

$OutDir = Join-Path $RootDir 'target\package'
$InputDir = Join-Path $OutDir 'input'
$ModulesDir = Join-Path $OutDir 'javafx-modules'

$DesktopVersion = (& mvn -q -pl desktop help:evaluate '-Dexpression=project.version' '-DforceStdout')
if ($LASTEXITCODE -ne 0) { throw "Could not resolve desktop project version (exit $LASTEXITCODE)." }
$DesktopVersion = ($DesktopVersion | Out-String).Trim()
$CoreVersion = (& mvn -q -pl core help:evaluate '-Dexpression=project.version' '-DforceStdout')
if ($LASTEXITCODE -ne 0) { throw "Could not resolve core project version (exit $LASTEXITCODE)." }
$CoreVersion = ($CoreVersion | Out-String).Trim()

if (Test-Path -LiteralPath $OutDir) {
  Remove-Item -LiteralPath $OutDir -Recurse -Force
}
New-Item -ItemType Directory -Path $InputDir, $ModulesDir -Force | Out-Null

$mvnArgs = @(
  '-q', '-pl', 'desktop', '-am', 'package', 'dependency:copy-dependencies',
  '-DincludeScope=runtime',
  "-DoutputDirectory=$InputDir"
)
if ($SkipTests) {
  $mvnArgs += '-DskipTests'
}
Write-Host 'Building jars and collecting runtime dependencies...'
& mvn @mvnArgs
if ($LASTEXITCODE -ne 0) { throw "Maven build failed (exit $LASTEXITCODE)." }

Copy-Item -LiteralPath (Join-Path $RootDir "core\target\core-$CoreVersion.jar") -Destination $InputDir -Force
Copy-Item -LiteralPath (Join-Path $RootDir "desktop\target\desktop-$DesktopVersion.jar") -Destination $InputDir -Force

# Put the real modular JavaFX jars on the runtime image's module path and
# discard the empty classifier-less placeholders Maven resolves too.
$jars = @(Get-ChildItem -LiteralPath $InputDir -Filter 'javafx-*.jar')
foreach ($jar in $jars) {
  $entries = & jar tf $jar.FullName
  if ($LASTEXITCODE -ne 0) { throw "jar tf failed for $($jar.Name) (exit $LASTEXITCODE)." }
  if ($entries -contains 'module-info.class') {
    Move-Item -LiteralPath $jar.FullName -Destination (Join-Path $ModulesDir $jar.Name) -Force
  } else {
    Remove-Item -LiteralPath $jar.FullName -Force
  }
}
$moduleJars = @(Get-ChildItem -LiteralPath $ModulesDir -Filter 'javafx-*.jar' -ErrorAction SilentlyContinue)
if ($moduleJars.Count -eq 0) {
  throw 'No modular JavaFX jars found among Maven dependencies.'
}

$jpackageArgs = @(
  '--type', 'app-image',
  '--name', $AppName,
  '--app-version', $AppVersion,
  '--vendor', 'Learn2Play Music',
  '--description', 'Saxophone practice with MusicXML sheet music',
  '--copyright', 'Copyright 2026 Learn2Play Music',
  '--input', $InputDir,
  '--main-jar', "desktop-$DesktopVersion.jar",
  '--main-class', 'com.learn2playmusic.desktop.Main',
  '--dest', $OutDir,
  '--module-path', $ModulesDir,
  '--add-modules', 'javafx.controls,javafx.swing,java.desktop,java.logging,java.prefs,java.xml,java.naming,jdk.unsupported',
  '--java-options', '--enable-native-access=ALL-UNNAMED,javafx.graphics'
)
Write-Host "Building $AppName app image for windows-x86_64..."
& jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw "jpackage app-image failed (exit $LASTEXITCODE)." }

$AppImage = Join-Path $OutDir $AppName
Write-Host "App image: $AppImage"

if (-not $SkipArchive) {
  $Archive = Join-Path $OutDir "$AppName-windows-x86_64-$ArtifactVersion.zip"
  Write-Host 'Building ZIP...'
  Compress-Archive -Path $AppImage -DestinationPath $Archive -CompressionLevel Optimal
  Write-Host "Artifact: $Archive"
}
