#Requires -Version 7.2
<#
  PITSCC SessionStart hook: verifies the project boundary and governance settings, then injects
  the permanent rules and the active task (with its skills) into the session context.
#>
$ErrorActionPreference = 'Stop'
try {
    Import-Module (Join-Path $PSScriptRoot 'lib\Governance.psm1') -Force
    [void][Console]::In.ReadToEnd()
    $root = Get-GovRoot
    $settings = Get-GovSettings $root
    $lines = [System.Collections.Generic.List[string]]::new()
    $lines.Add('PITSCC GOVERNANCE ACTIVE. You are PRIMARY_PROJECT_ENGINEER (single agent). Read AGENTS.md first.')
    $lines.Add('Permanent rules: PROJECT BOUNDARY + SINGLE AGENT + ONE TASK + PLAN ATTACHED TO SKILL + NO GIT + NO DESTRUCTIVE COMMANDS + NO EASYVISTA INTEGRATION.')
    $task = $null
    try { $task = Get-ActiveTask $root $settings } catch { $lines.Add("WARNING: active-task.json is invalid: $($_.Exception.Message). Do not modify project files; report to the owner.") }
    if ($task) {
        $problem = Test-ActiveTaskValid $root $settings $task
        $lines.Add("Active task: $($task.task_id) ($($task.plan_id)) '$($task.title)' status=$($task.status).")
        $lines.Add('Load these skills before any change: ' + ((@($task.skills) | ForEach-Object { ".project-governance/skills/$_/SKILL.md" }) -join ', '))
        $lines.Add('Allowed paths: ' + (@($task.allowed_paths) -join ', '))
        if ($problem) { $lines.Add("Task problem: $problem") }
    }
    else {
        $lines.Add('No active task. Wait for the owner to authorize one from .project-governance/plans/TASK_REGISTRY.md. No application implementation may start.')
    }
    $out = @{ hookSpecificOutput = @{ hookEventName = 'SessionStart'; additionalContext = ($lines -join "`n") } }
    [Console]::Out.Write(($out | ConvertTo-Json -Compress -Depth 4))
    exit 0
}
catch {
    $msg = "PITSCC GOVERNANCE FAILURE at session start: $($_.Exception.Message). STOP: do not modify any file; report this to the owner."
    $out = @{ hookSpecificOutput = @{ hookEventName = 'SessionStart'; additionalContext = $msg } }
    [Console]::Out.Write(($out | ConvertTo-Json -Compress -Depth 4))
    exit 0
}
