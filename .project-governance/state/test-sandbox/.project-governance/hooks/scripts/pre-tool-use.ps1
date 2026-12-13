#Requires -Version 7.2
<#
  PITSCC PreToolUse hook (PRE-EXECUTION, COMMAND VALIDATION, FILE MODIFICATION, SECURITY policies).
  Input : Claude Code hook JSON on stdin (tool_name, tool_input, cwd).
  Output: exit 0 = no objection (normal permission flow); exit 2 + stderr reason = blocked.
  Any unexpected error blocks the operation (FAIL-SAFE policy).
#>
$ErrorActionPreference = 'Stop'

function Stop-WithBlock([string]$Reason) {
    [Console]::Error.WriteLine("[PITSCC governance] BLOCKED: $Reason")
    [Console]::Error.WriteLine('See AGENTS.md and .project-governance/agents/AGENT_RESTRICTIONS.md. Do not retry the same action another way; report it.')
    exit 2
}

try {
    Import-Module (Join-Path $PSScriptRoot 'lib\Governance.psm1') -Force
    $raw = [Console]::In.ReadToEnd()
    if ([string]::IsNullOrWhiteSpace($raw)) { Stop-WithBlock 'Empty hook input (fail-safe).' }
    $hookInput = $raw | ConvertFrom-Json -AsHashtable
    $root = Get-GovRoot
    $settings = Get-GovSettings $root

    $tool = [string]$hookInput.tool_name
    $ti = if ($hookInput.tool_input) { $hookInput.tool_input } else { @{} }
    $cwd = if ($hookInput.cwd) { [string]$hookInput.cwd } else { $root }

    # Single-agent policy and governance-bypassing tools
    if ($settings.agent_policy.blocked_tools -contains $tool) {
        Stop-WithBlock "Tool '$tool' is prohibited: single agent (PRIMARY_PROJECT_ENGINEER), no subagents, worktrees or parallel sessions."
    }
    foreach ($rx in @($settings.agent_policy.blocked_tool_patterns)) {
        if ($rx -and $tool -match $rx) { Stop-WithBlock "Tool '$tool' bypasses governance checks and is prohibited; use the built-in Read/Edit/Write/Bash/PowerShell tools." }
    }

    $reason = $null
    switch -Regex ($tool) {
        '^Bash$' {
            $reason = Test-CommandPolicy -Root $root -Settings $settings -Command ([string]$ti.command) -Shell 'bash' -Cwd $cwd
        }
        '^PowerShell$' {
            $reason = Test-CommandPolicy -Root $root -Settings $settings -Command ([string]$ti.command) -Shell 'powershell' -Cwd $cwd
        }
        '^(Write|Edit|MultiEdit|NotebookEdit)$' {
            $path = if ($ti.file_path) { [string]$ti.file_path } elseif ($ti.notebook_path) { [string]$ti.notebook_path } else { $null }
            if (-not $path) { Stop-WithBlock "Tool '$tool' without a file path." }
            $full = Resolve-GovPath $path $cwd
            $exists = Test-Path -LiteralPath $full
            $reason = Test-WriteAllowed -Root $root -Settings $settings -FullPath $full -Tool $tool -IsOverwrite ($tool -eq 'Write' -and $exists)
            if (-not $reason) {
                $content = switch ($tool) {
                    'Write' { [string]$ti.content }
                    'Edit' { [string]$ti.new_string }
                    'MultiEdit' { (@($ti.edits) | ForEach-Object { [string]$_.new_string }) -join "`n" }
                    'NotebookEdit' { [string]$ti.new_source }
                }
                $rel = if (Test-InsideRoot $full $root) { Get-RelPath $full $root } else { $full }
                $reason = Test-ContentPolicy -Root $root -Settings $settings -RelOrName $rel -Content $content
            }
        }
        default { exit 0 }
    }
    if ($reason) { Stop-WithBlock $reason }
    exit 0
}
catch {
    Stop-WithBlock "Governance hook failure (fail-safe stop): $($_.Exception.Message)"
}
