# The Stata runner builds these report writers before starting the isolated tests.
$ErrorActionPreference = 'Stop'
$support = Join-Path $PSScriptRoot '../../../.codex-runs/stata-support'
$classes = Join-Path $support 'conditions38-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = 'Problems30', 'Notes32', 'Follow33', 'Notices36', 'Never37', 'Conditions38' | ForEach-Object {
    Join-Path $PSScriptRoot "fixtures/$_.java"
}
& (Join-Path $env:JAVA_HOME 'bin/javac.exe') --release 8 -encoding UTF-8 -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Could not build the condition report fixture' }
& (Join-Path $env:JAVA_HOME 'bin/jar.exe') cfe (Join-Path $support 'conditions38.jar') Conditions38 -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Could not package the condition report fixture' }
