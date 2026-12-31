# The Stata runner builds the report fixture with the existing section writers.
$ErrorActionPreference = 'Stop'
$support = Join-Path $PSScriptRoot '../../../.codex-runs/stata-support'
$classes = Join-Path $support 'follow33-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = 'Problems30.java', 'Notes32.java', 'Follow33.java' | ForEach-Object {
    Join-Path $PSScriptRoot "fixtures/$_"
}
& (Join-Path $env:JAVA_HOME 'bin/javac.exe') --release 8 -encoding UTF-8 -d $classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Cannot build the correction report fixture' }
& (Join-Path $env:JAVA_HOME 'bin/jar.exe') cfe (Join-Path $support 'follow33.jar') Follow33 -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Cannot package the correction report fixture' }
