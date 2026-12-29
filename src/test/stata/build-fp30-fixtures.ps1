# The Stata runner builds test doubles before launching the child processes.
$ErrorActionPreference = 'Stop'
$support = Join-Path $PSScriptRoot '../../../.codex-runs/stata-support'
$classes = Join-Path $support 'fp30-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
& (Join-Path $env:JAVA_HOME 'bin/javac.exe') --release 8 -encoding UTF-8 -d $classes (Join-Path $PSScriptRoot 'fixtures/Problems30.java')
if ($LASTEXITCODE -ne 0) { throw 'Cannot compile the Amendment 30 report fixture' }
& (Join-Path $env:JAVA_HOME 'bin/jar.exe') cfe (Join-Path $support 'fp30.jar') Problems30 -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Cannot package the Amendment 30 report fixture' }
