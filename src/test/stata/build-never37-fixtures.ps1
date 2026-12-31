# Extend the existing report writers in the runner's disposable support directory.
$ErrorActionPreference = 'Stop'
$support = Join-Path $PSScriptRoot '../../../.codex-runs/stata-support'
$classes = Join-Path $support 'never37-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = 'Problems30', 'Notes32', 'Follow33', 'Notices36', 'Never37' | ForEach-Object {
    Join-Path $PSScriptRoot "fixtures/$_.java"
}
& (Join-Path $env:JAVA_HOME 'bin/javac.exe') --release 8 -encoding UTF-8 -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Cannot build the repeat report fixture' }
& (Join-Path $env:JAVA_HOME 'bin/jar.exe') cfe (Join-Path $support 'never37.jar') Never37 -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Cannot package the repeat report fixture' }
