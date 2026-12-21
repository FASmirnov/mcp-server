#
# Builds the FAS-Mcp server on Windows.
#
# Usage:
#   .\build.ps1              # compile, test, build the shaded jar
#   .\build.ps1 -SkipTests   # build without running tests
#   .\build.ps1 -Native      # additionally create a jpackage app-image
#   .\build.ps1 -Installer   # additionally create Windows installers (msi/exe)
#
[CmdletBinding()]
param(
    [switch]$SkipTests,
    [switch]$Native,
    [switch]$Installer
)

$ErrorActionPreference = "Stop"
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ScriptDir

function Find-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
        return $env:JAVA_HOME
    }
    foreach ($candidate in Get-ChildItem -Path "$ScriptDir\.tools" -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue) {
        $home1 = Join-Path $candidate.FullName "Contents\Home"
        if (Test-Path "$home1\bin\java.exe") { return $home1 }
        if (Test-Path "$candidate.FullName\bin\java.exe") { return $candidate.FullName }
    }
    if (Get-Command java -ErrorAction SilentlyContinue) {
        $javaCmd = (Get-Command java).Source
        return (Resolve-Path "$([System.IO.Path]::GetDirectoryName($javaCmd))\..").Path
    }
    return $null
}

function Find-Maven {
    $mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue
    if ($mvnCmd) { return $mvnCmd.Source }
    $mvnw = Join-Path $ScriptDir "mvnw.cmd"
    if (Test-Path $mvnw) { return $mvnw }
    foreach ($candidate in Get-ChildItem -Path "$ScriptDir\.tools" -Directory -Filter "apache-maven-*" -ErrorAction SilentlyContinue) {
        $mvn = Join-Path $candidate.FullName "bin\mvn.cmd"
        if (Test-Path $mvn) { return $mvn }
    }
    return $null
}

$javaHome = Find-JavaHome
if (-not $javaHome) {
    Write-Error "JDK 21 or newer was not found. Set JAVA_HOME or place a JDK into .\$ScriptDir\.tools"
    exit 1
}
$env:JAVA_HOME = $javaHome
$env:PATH = "$javaHome\bin;$env:PATH"

$mvn = Find-Maven
if (-not $mvn) {
    Write-Error "Maven was not found. Install Maven or place it into .\$ScriptDir\.tools"
    exit 1
}

Write-Host "Using JDK:   $javaHome"
Write-Host "Using Maven: $mvn"

# Single source of truth for the release version: pom.xml.
# The git tag for a release must be v<VERSION> (e.g. pom 1.0.0 -> tag v1.0.0).
$version = ([xml](Get-Content "$ScriptDir\pom.xml")).project.version
if (-not $version) {
    Write-Error "Cannot determine project version from pom.xml"
    exit 1
}
Write-Host "Project version: $version"

if ($SkipTests) {
    & $mvn -B clean package "-DskipTests"
} else {
    & $mvn -B clean verify
}
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$jar = Join-Path $ScriptDir "target\fas-mcp-$version-all.jar"
if (-not (Test-Path $jar)) {
    Write-Error "Expected artifact not found: $jar"
    exit 1
}

Write-Host ""
Write-Host "Build succeeded."
Write-Host "  Executable jar: $jar"
Write-Host "  Size:           $([math]::Round((Get-Item $jar).Length / 1MB, 2)) MB"
Write-Host ""
Write-Host "Run with: java -jar target\fas-mcp-$version-all.jar --config config\application.yml"

if ($Native) {
    $jpackage = Join-Path $javaHome "bin\jpackage.exe"
    if (-not (Test-Path $jpackage)) {
        Write-Error "jpackage is not available in $javaHome\bin"
        exit 1
    }
    $dist = Join-Path $ScriptDir "dist"
    if (Test-Path $dist) { Remove-Item -Recurse -Force $dist }
    New-Item -ItemType Directory -Path $dist | Out-Null

    Write-Host ""
    Write-Host "Creating native distribution with jpackage..."
    $icon = Join-Path $ScriptDir "src\main\resources\installer\icon.ico"
    $nativeArgs = @(
        "--type", "app-image",
        "--name", "FAS-Mcp",
        "--input", (Join-Path $ScriptDir "target"),
        "--main-jar", "fas-mcp-$version-all.jar",
        "--main-class", "com.fas.mcp.application.Application",
        "--dest", $dist,
        "--java-options", "-Dfile.encoding=UTF-8",
        "--java-options", "-Dfas.mcp.ui=true",
        "--java-options", "-Xmx512m",
        "--vendor", "FAS",
        "--app-version", $version,
        "--description", "FAS-Mcp: read-only MCP server for Jira, Confluence, Bitbucket and GitLab",
        "--copyright", "Copyright (c) 2026 FAS"
    )
    if (Test-Path $icon) { $nativeArgs += @("--icon", $icon) }
    & $jpackage @nativeArgs
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Write-Host "Native distribution created in: $dist\FAS-Mcp"
}

if ($Installer) {
    $jpackage = Join-Path $javaHome "bin\jpackage.exe"
    if (-not (Test-Path $jpackage)) {
        Write-Error "jpackage is not available in $javaHome\bin"
        exit 1
    }

    $installerDist = Join-Path $ScriptDir "dist\installers"
    if (Test-Path $installerDist) { Remove-Item -Recurse -Force $installerDist }
    New-Item -ItemType Directory -Path $installerDist | Out-Null

    $icon = Join-Path $ScriptDir "src\main\resources\installer\icon.ico"
    $commonArgs = @(
        "--name", "FAS-Mcp",
        "--input", (Join-Path $ScriptDir "target"),
        "--main-jar", "fas-mcp-$version-all.jar",
        "--main-class", "com.fas.mcp.application.Application",
        "--dest", $installerDist,
        "--java-options", "-Dfile.encoding=UTF-8",
        "--java-options", "-Dfas.mcp.ui=true",
        "--java-options", "-Xmx512m",
        "--vendor", "FAS",
        "--app-version", $version,
        "--description", "FAS-Mcp: read-only MCP server for Jira, Confluence, Bitbucket and GitLab",
        "--copyright", "Copyright (c) 2026 FAS"
    )
    if (Test-Path $icon) { $commonArgs += @("--icon", $icon) }

    $built = 0
    foreach ($type in @("msi", "exe")) {
        # Shortcut/menu/dir-chooser flags apply to both installer types.
        $extraArgs = @("--win-dir-chooser", "--win-menu", "--win-shortcut")
        $allArgs = @("--type", $type) + $commonArgs + $extraArgs
        Write-Host ""
        Write-Host "Creating $type installer (this may take a few minutes)..."
        & $jpackage @allArgs
        if ($LASTEXITCODE -eq 0) {
            $built++
        } else {
            Write-Warning "$type installer failed; see jpackage output above."
        }
    }

    if ($built -eq 0) {
        Write-Error "No Windows installer was built."
        exit 1
    }

    Write-Host ""
    Write-Host "Installers created in: $installerDist"
    Get-ChildItem -Path $installerDist -File | ForEach-Object { Write-Host $_.FullName }
}
