$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../../..')).Path
$support = Join-Path $repo '.codex-runs/stata-support'
$classes = Join-Path $support 'corrections-help-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
& (Join-Path $env:JAVA_HOME 'bin/javac.exe') --release 8 -encoding UTF-8 -d $classes (Join-Path $PSScriptRoot 'fixtures/CorrectionsHelpChecks.java')
if ($LASTEXITCODE -ne 0) { throw 'Amendment 21 help checks did not compile' }
& (Join-Path $env:JAVA_HOME 'bin/java.exe') -cp $classes CorrectionsHelpChecks
if ($LASTEXITCODE -ne 0) { throw 'Amendment 21 help checker self-tests failed' }
& (Join-Path $env:JAVA_HOME 'bin/jar.exe') cf (Join-Path $support 'corrections-help.jar') -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Amendment 21 help checks could not be packaged' }
