# Built by stata-tests.ps1 alongside the other simulator doubles.
$ErrorActionPreference = 'Stop'
$support = Join-Path $PSScriptRoot '../../../.codex-runs/stata-support'
$classes = Join-Path $support 'notes32-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
& (Join-Path $env:JAVA_HOME 'bin/javac.exe') --release 8 -encoding UTF-8 -d $classes `
    (Join-Path $PSScriptRoot 'fixtures/Problems30.java') (Join-Path $PSScriptRoot 'fixtures/Notes32.java')
if ($LASTEXITCODE -ne 0) { throw 'Cannot compile the blocking notes fixture' }
& (Join-Path $env:JAVA_HOME 'bin/jar.exe') cfe (Join-Path $support 'notes32.jar') Notes32 -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Cannot package the blocking notes fixture' }
