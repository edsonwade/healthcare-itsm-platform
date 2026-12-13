#Requires -Version 7.2
<#
  PITSCC PostToolUse hook (POST-EXECUTION policy, change recording).
  Appends one JSON line per file modification or command to .project-governance/state/change-log.jsonl
  with the active task id. The Stop hook uses this log to verify task scope.
  PostToolUse cannot undo an action; on failure it reports to Claude via exit 2 so the agent stops.
#>
$ErrorActionPreference = 'Stop'
try {
    Import-Module (Join-Path $PSScriptRoot 'lib\Governance.psm1') -Force
    $hookInput = [Console]::In.ReadToEnd() | ConvertFrom-Json -AsHashtable
    $root = Get-GovRoot
    $settings = Get-GovSettings $root
    $tool = [string]$hookInput.tool_name
    $ti = if ($hookInput.tool_input) { $hookInput.tool_input } else { @{} }
    $cwd = if ($hookInput.cwd) { [string]$hookInput.cwd } else { $root }

    $taskId = 'NO-ACTIVE-TASK'
    try { $t = Get-ActiveTask $root $settings; if ($t) { $taskId = $t.task_id } } catch { $taskId = 'INVALID-ACTIVE-TASK' }

    $entry = [ordered]@{ ts = (Get-Date).ToUniversalTime().ToString('o'); task_id = $taskId; tool = $tool }
    $p = if ($ti.file_path) { [string]$ti.file_path } elseif ($ti.notebook_path) { [string]$ti.notebook_path } else { $null }
    if ($p) {
        $full = Resolve-GovPath $p $cwd
        $entry.path = if (Test-InsideRoot $full $root) { Get-RelPath $full $root } else { $full }
        if (-not (Test-InsideRoot $full $root)) { $entry.violation = 'outside-project' }
    }
    elseif ($ti.command) { $entry.command = [string]$ti.command }
    else { exit 0 }

    $log = Join-Path $root ($settings.task_policy.change_log_file.Replace('/', '\'))
    $dir = Split-Path $log -Parent
    if (-not (Test-Path -LiteralPath $dir)) { [void](New-Item -ItemType Directory -Path $dir) }
    [System.IO.File]::AppendAllText($log, (($entry | ConvertTo-Json -Compress) + [Environment]::NewLine))

    if ($entry.Contains('violation')) {
        [Console]::Error.WriteLine("[PITSCC governance] VIOLATION recorded: '$($entry.path)' is outside the project. STOP and report.")
        exit 2
    }
    exit 0
}
catch {
    [Console]::Error.WriteLine("[PITSCC governance] Post-execution hook failure (fail-safe): $($_.Exception.Message). STOP and report.")
    exit 2
}
