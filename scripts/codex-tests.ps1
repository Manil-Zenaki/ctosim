<#
.SYNOPSIS
  Runs Codex in a fresh session to write (or adjudicate) the unit tests for one spec,
  then commits the result with a Test-Author trailer.

.EXAMPLE
  .\scripts\codex-tests.ps1 specs\01-form-loader.md
  .\scripts\codex-tests.ps1 specs\01-form-loader.md -Dispute
#>
param(
    [Parameter(Mandatory = $true)][string]$Spec,
    [switch]$Dispute,
    [switch]$NoCommit,
    # Restricts a run to one part of the spec, e.g. a newly added amendment.
    [string]$Focus,
    # Set here rather than left to the user's Codex settings, so that runs are comparable.
    [string]$Model = 'gpt-6.3-astra',
    [string]$Effort = 'high'
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
Set-Location $repo

# --- Locate tools -----------------------------------------------------------
$codex = Get-Command codex -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $codex) {
    $codex = Get-ChildItem "$env:USERPROFILE\.vscode\extensions\openai.chatgpt-*\bin\windows-x86_64\codex.exe" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $codex) { throw 'Codex CLI not found (install it or the ChatGPT VS Code extension).' }

if (-not $env:JAVA_HOME) {
    # Stata's updates change the JDK's folder name: take the latest Java 21 it ships.
    $env:JAVA_HOME = Get-ChildItem 'C:\Program Files\StataNow19\utilities\java\windows-x64\zulu-jdk21*' -Directory |
        Sort-Object { [version]($_.Name -replace '^zulu-jdk', '') } -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
# Project-local Maven distribution and repository (see .mvn/maven.config): the Codex sandbox
# cannot read the user's ~/.m2, and copying it on every run filled .tools with duplicates.
$env:MAVEN_USER_HOME = Join-Path $repo '.tools\maven-home'

# --- Preconditions ----------------------------------------------------------
$specPath = (Resolve-Path $Spec).Path
$specRel = (Resolve-Path -Relative $specPath) -replace '^\.\\', '' -replace '\\', '/'
$specBase = [IO.Path]::GetFileNameWithoutExtension($specPath)          # e.g. 01-form-loader
$module = $specBase -replace '^\d+-', ''                               # e.g. form-loader
$questions = "specs/$specBase.questions.md"
$disputes = "specs/$specBase.disputes.md"

if (git status --porcelain) { throw 'Working tree is not clean; commit or stash first.' }
if ($Dispute -and -not (Test-Path $disputes)) { throw "No disputes file: $disputes" }

# --- Prompt -----------------------------------------------------------------
$specText = Get-Content $specPath -Raw
$language = if ($specText -match '(?m)^Language:\s*Python') { 'python' }
            elseif ($specText -match '(?m)^Language:\s*Stata') { 'stata' }
            else { 'java' }
$isPython = $language -eq 'python'
$testDir = switch ($language) { 'python' { 'converter/tests' } 'stata' { 'src/test/stata' } default { 'src/test' } }
$mainDir = switch ($language) { 'python' { 'converter/src' } 'stata' { 'stata' } default { 'src/main' } }

if ($Dispute) {
    $prompt = @"
Read AGENTS.md. You are adjudicating a dispute about the tests for the spec $specRel.
Read the spec, then $disputes, then the disputed tests under $testDir/.
Decide strictly on the spec. If a test is wrong, fix it. If it is right, keep it.
Append your decision and reasoning for each disputed point at the end of $disputes.
Do not run Maven or javac: the calling script compiles the tests after you finish and sends you
the errors, if any. Do not read implementation code under $mainDir/ beyond the public signatures.
"@
} elseif ($language -eq 'stata') {
    $prompt = @"
Read AGENTS.md, then the spec $specRel. Write comprehensive tests for this Stata command as
do-files under src/test/stata (one test_*.do per area; helpers and fixtures alongside, fixtures
under src/test/stata/fixtures). Each test do-file must stop with an error when an expectation
fails and run to the end otherwise. Record ambiguities and the assumptions you made in $questions.
Run only your new ones, once, with: powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1 -Filter '<your files>*'
(failing tests are expected because the command is not implemented yet).
"@
} elseif ($isPython) {
    $prompt = @"
Read AGENTS.md, then the spec $specRel. Write comprehensive pytest tests for this module
under converter/tests (fixtures under converter/tests/fixtures). Record ambiguities and the
assumptions you made in $questions. Make sure the tests are collected without errors with:
.venv\Scripts\python -m pytest converter/tests -q --collect-only
(failing tests are expected because the module is not implemented yet).
"@
} else {
    $prompt = @"
Read AGENTS.md, then the spec $specRel. Write comprehensive JUnit 5 tests for this module
under src/test/java (and fixtures under src/test/resources). Record ambiguities and the
assumptions you made in $questions. Do not run Maven or javac: the calling script compiles the
tests after you finish and sends you the errors, if any (failing tests are expected because
the module is not implemented yet).
"@
}
if ($Focus -and -not $Dispute) {
    $prompt += @"

Existing tests for this spec are already committed and must be kept. In this run, add tests
only for this part of the spec: $Focus. Put them in new test files or classes; do not rewrite
existing ones.
"@
    # The part itself goes in the prompt: every file read stays in the context of all later calls.
    $lines = $specText -split "`r?`n"
    # Several parts can be given: 'Amendment 34, Amendment 35'.
    $parts = @(foreach ($part in ($Focus -split '\s*,\s*')) {
        for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -match "^## $([regex]::Escape($part))(:|\s*$)") { break } }
        if ($i -lt $lines.Count) {
            $to = $i + 1
            while ($to -lt $lines.Count -and $lines[$to] -notmatch '^## ') { $to++ }
            $lines[$i..($to - 1)]
        }
    })
    if ($parts.Count) {
        $prompt += @"

Its text follows. Do not read the whole spec file: search it, and the other specs, only for the
sections this part refers to.

$($parts -join "`n")
"@
    }
}

# --- Run Codex --------------------------------------------------------------
New-Item -ItemType Directory -Force .codex-runs | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$log = ".codex-runs/$stamp-$specBase$(if ($Dispute) { '-dispute' }).log"
$last = ".codex-runs/$stamp-$specBase-last.md"

Write-Host "Running Codex (fresh session) on $specRel ..."
# Codex writes progress to stderr; in Windows PowerShell 5.1 that must not be fatal.
$ErrorActionPreference = 'Continue'
$prompt | & $codex exec --model $Model -c "model_reasoning_effort=$Effort" --no-subagents `
    --sandbox workspace-write --cd $repo --output-last-message $last - 2>&1 |
    ForEach-Object { "$_" } | Tee-Object -FilePath $log | Out-Null
$codexExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($codexExit -ne 0) { throw "Codex exited with code $codexExit; see $log" }

$session = (Select-String -Path $log -Pattern 'session id:\s*(\S+)' | Select-Object -First 1).Matches.Groups[1].Value

# --- Compile the tests ------------------------------------------------------
# Maven cannot run in the Codex sandbox, so it runs here. Codex gets the errors once, in the
# same session: it already knows the spec and its tests.
function Get-CompileErrors {
    # An unchanged test that a new signature breaks is only seen when everything is compiled again.
    Remove-Item -Recurse -Force target/test-classes, target/maven-status -ErrorAction SilentlyContinue
    $out = & cmd /c "mvnw.cmd -o -q test-compile 2>&1"
    if ($LASTEXITCODE -eq 0) { return $null }
    return ($out | Where-Object { $_ -match 'ERROR' } | Select-Object -First 40) -join "`n"
}
if ($language -eq 'java') {
    $errors = Get-CompileErrors
    if ($errors) {
        Write-Host 'The tests do not compile; sending the errors to Codex ...'
        $ErrorActionPreference = 'Continue'
        "Your tests do not compile. Fix them; do not run Maven or javac.`n`n$errors" |
            & $codex exec --sandbox workspace-write --cd $repo resume $session - 2>&1 |
            ForEach-Object { "$_" } | Tee-Object -FilePath $log -Append | Out-Null
        $ErrorActionPreference = 'Stop'
        $errors = Get-CompileErrors
        if ($errors) { throw "The tests still do not compile; left uncommitted. See $log`n$errors" }
    }
}

# --- What the run cost ------------------------------------------------------
$codexHome = if ($env:CODEX_HOME) { $env:CODEX_HOME } else { "$env:USERPROFILE\.codex" }
$rollout = Get-ChildItem "$codexHome\sessions" -Recurse -Filter "*$session.jsonl" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($rollout) {
    $counts = @(Select-String -Path $rollout.FullName -Pattern '"type":"token_count"' -SimpleMatch)
    if ($counts.Count -gt 0) {
        $p = ($counts[-1].Line | ConvertFrom-Json).payload
        $u = $p.info.total_token_usage
        Write-Host ("Codex: {0} calls, {1:N0} input tokens ({2:N0} not cached), {3:N0} output; quota used: {4}% (short window), {5}% (long window)" -f
            $counts.Count, $u.input_tokens, ($u.input_tokens - $u.cached_input_tokens), $u.output_tokens,
            $p.rate_limits.primary.used_percent, $p.rate_limits.secondary.used_percent)
    }
}

# --- Enforce Codex's write scope --------------------------------------------
$allowed = '^(src/test/|converter/tests/|' + [regex]::Escape($questions) + '$|' + [regex]::Escape($disputes) + '$)'
$changed = @(git status --porcelain --untracked-files=all | ForEach-Object { $_.Substring(3) -replace '"', '' })
$outOfScope = @($changed | Where-Object { $_ -notmatch $allowed })
if ($outOfScope.Count -gt 0) {
    Write-Warning "Codex changed files outside its scope; reverting them:`n  $($outOfScope -join "`n  ")"
    foreach ($f in $outOfScope) {
        git ls-files --error-unmatch -- $f 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { git checkout -- $f } else { Remove-Item -Force -Recurse $f }
    }
}

$inScope = @($changed | Where-Object { $_ -match $allowed })
if ($inScope.Count -eq 0) { Write-Warning 'Codex produced no test changes.'; exit 1 }

# --- Commit -----------------------------------------------------------------
if ($NoCommit) { Write-Host "Changes left uncommitted. Transcript: $log"; exit 0 }

git add -- $inScope
$subject = if ($Dispute) { "test($module): adjudicate disputed tests" }
           elseif ($Focus) { "test($module): add tests for $Focus" }
           else { "test($module): add unit tests from spec" }
$body = "Written by Codex in a fresh session from $specRel only.`n`nTest-Author: codex`nCodex-Session: $session"
git commit -q -m $subject -m $body
if ($LASTEXITCODE -ne 0) { throw 'git commit failed.' }
Write-Host "Committed: $subject (session $session). Transcript: $log"
