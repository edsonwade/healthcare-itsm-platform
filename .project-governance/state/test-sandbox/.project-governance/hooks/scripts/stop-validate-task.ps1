#Requires -Version 7.2
<#
  PITSCC Stop hook (TASK COMPLETION policy).
  If state/active-task.json claims status 'completed', verify acceptance criteria, evidence,
  executed tests, registry status, skills and change scope. Exit 2 blocks the agent from
  finishing and returns the list of problems so it fixes the claim (or marks the task blocked).
#>
$ErrorActionPreference = 'Stop'
try {
    Import-Module (Join-Path $PSScriptRoot 'lib\Governance.psm1') -Force
    $raw = [Console]::In.ReadToEnd()
    $hookInput = if ([string]::IsNullOrWhiteSpace($raw)) { @{} } else { $raw | ConvertFrom-Json -AsHashtable }
    if ($hookInput.stop_hook_active) { exit 0 }   # avoid infinite stop loops; first block already reported
    $root = Get-GovRoot
    $settings = Get-GovSettings $root
    $problems = Test-TaskCompletion $root $settings
    if ($problems.Count -gt 0) {
        [Console]::Error.WriteLine('[PITSCC governance] Task completion claim rejected:')
        foreach ($p in $problems) { [Console]::Error.WriteLine(" - $p") }
        [Console]::Error.WriteLine('Fix the evidence or set status to "blocked" with blockers. Never mark incomplete tasks as complete.')
        exit 2
    }
    exit 0
}
catch {
    [Console]::Error.WriteLine("[PITSCC governance] Task completion hook failure (fail-safe): $($_.Exception.Message)")
    exit 2
}
