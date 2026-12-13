#Requires -Version 7.2
<#
  PITSCC governance framework validation (Phase 10). Read-only: inspects files, writes nothing.
  Usage (from project root): pwsh -NoProfile -File .project-governance/hooks/tests/Invoke-GovernanceValidation.ps1
#>
$ErrorActionPreference = 'Stop'
$root = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..')).TrimEnd('\')
$gov = Join-Path $root '.project-governance'
$checks = [System.Collections.Generic.List[object]]::new()
function Add-Check([string]$Area, [string]$Name, [bool]$Pass, [string]$Detail = '') {
    $checks.Add([pscustomobject]@{ Area = $Area; Check = $Name; Pass = $Pass; Detail = $Detail })
}

# 1. structure
$required = @(
  'AGENTS.md', 'CLAUDE.md', '.gitignore', '.claude/settings.json',
  '.project-governance/PROJECT_GOVERNANCE.md',
  '.project-governance/architecture/SYSTEM_ARCHITECTURE.md', '.project-governance/architecture/APPLICATION_ARCHITECTURE.md',
  '.project-governance/architecture/DATABASE_ARCHITECTURE.md', '.project-governance/architecture/BACKEND_ARCHITECTURE.md',
  '.project-governance/architecture/FRONTEND_ARCHITECTURE.md', '.project-governance/architecture/SECURITY_ARCHITECTURE.md',
  '.project-governance/architecture/SLA_ARCHITECTURE.md', '.project-governance/architecture/ARCHITECTURE_DECISIONS.md',
  '.project-governance/plans/MASTER_PLAN.md', '.project-governance/plans/IMPLEMENTATION_ROADMAP.md',
  '.project-governance/plans/DEVELOPMENT_PHASES.md', '.project-governance/plans/TASK_REGISTRY.md', '.project-governance/plans/PLAN_SKILL_MAPPING.md',
  '.project-governance/agents/AGENT_GOVERNANCE.md', '.project-governance/agents/AGENT_RESTRICTIONS.md', '.project-governance/agents/TASK_EXECUTION_RULES.md',
  '.project-governance/hooks/HOOKS_POLICY.md', '.project-governance/hooks/PRE_EXECUTION_POLICY.md',
  '.project-governance/hooks/POST_EXECUTION_POLICY.md', '.project-governance/hooks/VALIDATION_POLICY.md',
  '.project-governance/hooks/scripts/pre-tool-use.ps1', '.project-governance/hooks/scripts/post-tool-use.ps1',
  '.project-governance/hooks/scripts/stop-validate-task.ps1', '.project-governance/hooks/scripts/session-start.ps1',
  '.project-governance/hooks/scripts/lib/Governance.psm1',
  '.project-governance/configuration/settings.json', '.project-governance/configuration/settings.schema.json',
  '.project-governance/configuration/active-task.schema.json',
  '.project-governance/quality/CODING_STANDARDS.md', '.project-governance/quality/TESTING_STANDARDS.md',
  '.project-governance/quality/SECURITY_STANDARDS.md', '.project-governance/quality/DEFINITION_OF_DONE.md')
$skills = @('java-springboot', 'postgresql', 'oracle', 'react-typescript', 'enterprise-ui-ux', 'database-design', 'testing-quality', 'security', 'sla-engine', 'project-documentation')
$required += $skills | ForEach-Object { ".project-governance/skills/$_/SKILL.md" }
$missing = @($required | Where-Object { -not (Test-Path -LiteralPath (Join-Path $root $_)) })
Add-Check 'Structure' "All $($required.Count) required files exist" ($missing.Count -eq 0) ($missing -join ', ')
$small = @($required | Where-Object { (Test-Path (Join-Path $root $_)) -and (Get-Item (Join-Path $root $_)).Length -lt 300 -and $_ -notin @('CLAUDE.md') })
Add-Check 'Structure' 'No empty/placeholder documents (< 300 bytes)' ($small.Count -eq 0) ($small -join ', ')

# 2. JSON schemas
$cfg = Join-Path $gov 'configuration'
Add-Check 'Settings' 'settings.json valid against settings.schema.json' ([bool](Test-Json -Path "$cfg/settings.json" -SchemaFile "$cfg/settings.schema.json" -ErrorAction SilentlyContinue))
$bad = (Get-Content "$cfg/settings.json" -Raw | ConvertFrom-Json -AsHashtable); $bad.agent_policy.max_active_agents = 2
Add-Check 'Settings' 'schema rejects max_active_agents = 2' (-not (Test-Json -Json ($bad | ConvertTo-Json -Depth 10) -SchemaFile "$cfg/settings.schema.json" -ErrorAction SilentlyContinue))
$bad = (Get-Content "$cfg/settings.json" -Raw | ConvertFrom-Json -AsHashtable); $bad.operations_policy.git_operations = 'allowed'
Add-Check 'Settings' 'schema rejects git_operations = allowed' (-not (Test-Json -Json ($bad | ConvertTo-Json -Depth 10) -SchemaFile "$cfg/settings.schema.json" -ErrorAction SilentlyContinue))
$s = Get-Content "$cfg/settings.json" -Raw | ConvertFrom-Json -AsHashtable
$flags = @{ 'max_active_agents=1' = ($s.agent_policy.max_active_agents -eq 1); 'max_active_tasks=1' = ($s.agent_policy.max_active_tasks -eq 1)
           'git prohibited' = ($s.operations_policy.git_operations -eq 'prohibited'); 'destructive prohibited' = ($s.operations_policy.destructive_operations -eq 'prohibited')
           'external modifications prohibited' = ($s.operations_policy.external_file_modifications -eq 'prohibited'); 'global config prohibited' = ($s.operations_policy.global_configuration_changes -eq 'prohibited')
           'task-to-skill mandatory' = ($s.task_policy.task_to_skill_requirement -eq 'mandatory'); 'hook enforcement mandatory' = ($s.hook_policy.hook_enforcement -eq 'mandatory')
           'validation before completion mandatory' = ($s.task_policy.validation_before_completion -eq 'mandatory'); 'sequential mandatory' = ($s.agent_policy.sequential_execution -eq 'mandatory')
           'agent identity' = ($s.agent_policy.primary_agent_identity -eq 'PRIMARY_PROJECT_ENGINEER') }
$off = @($flags.Keys | Where-Object { -not $flags[$_] })
Add-Check 'Settings' 'All mandatory governance flags set' ($off.Count -eq 0) ($off -join ', ')
$adapterRaw = Get-Content (Join-Path $root '.claude/settings.json') -Raw
$adapter = $adapterRaw | ConvertFrom-Json -AsHashtable
$events = @('SessionStart', 'PreToolUse', 'PostToolUse', 'Stop') | Where-Object { -not $adapter.hooks.Contains($_) }
Add-Check 'Hooks' 'Claude Code adapter defines SessionStart/PreToolUse/PostToolUse/Stop' ($events.Count -eq 0) ($events -join ', ')
$scriptsRef = [regex]::Matches($adapterRaw, 'hooks/scripts/([\w-]+\.ps1)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
$missingScripts = @($scriptsRef | Where-Object { -not (Test-Path (Join-Path $gov "hooks/scripts/$_")) })
Add-Check 'Hooks' 'Adapter references only existing scripts' ($missingScripts.Count -eq 0 -and @($scriptsRef).Count -ge 4) ($missingScripts -join ', ')

# 3. plans and plan-to-skill
$registry = Get-Content (Join-Path $gov 'plans/TASK_REGISTRY.md') -Raw
$blocks = [regex]::Matches($registry, '(?ms)```yaml\r?\n(.*?)```') | ForEach-Object { $_.Groups[1].Value }
$tasks = foreach ($b in $blocks) {
    [pscustomobject]@{
        Task = ([regex]::Match($b, '(?m)^task_id:\s*(\S+)')).Groups[1].Value
        Plan = ([regex]::Match($b, '(?m)^plan_id:\s*(\S+)')).Groups[1].Value
        Skills = @(([regex]::Match($b, '(?m)^skills:\s*\[(.*)\]')).Groups[1].Value -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
        Status = ([regex]::Match($b, '(?m)^status:\s*(\S+)')).Groups[1].Value
        Fields = @('objective', 'scope', 'dependencies', 'allowed_paths', 'prohibited_paths', 'acceptance_criteria', 'validation', 'title') | Where-Object { $b -notmatch "(?m)^$($_):" }
    }
}
Add-Check 'Plans' "Task registry contains 50 tasks" (@($tasks).Count -eq 50) "found $(@($tasks).Count)"
$noSkill = @($tasks | Where-Object { $_.Skills.Count -eq 0 }); Add-Check 'Plan-to-skill' 'Every task has >= 1 skill' ($noSkill.Count -eq 0) (($noSkill.Task) -join ', ')
$unknown = @($tasks | ForEach-Object { $t = $_; $t.Skills | Where-Object { $_ -notin $skills } | ForEach-Object { "$($t.Task):$_" } })
Add-Check 'Plan-to-skill' 'Every task skill exists' ($unknown.Count -eq 0) ($unknown -join ', ')
$incomplete = @($tasks | Where-Object { @($_.Fields).Count -gt 0 } | ForEach-Object { "$($_.Task) missing $($_.Fields -join '/')" })
Add-Check 'Plans' 'Every task has all mandatory fields' ($incomplete.Count -eq 0) ($incomplete -join '; ')
$plans = 1..19 | ForEach-Object { 'PLAN-{0:D3}' -f $_ }
$planNoTask = @($plans | Where-Object { $_ -notin $tasks.Plan }); Add-Check 'Plans' 'All 19 plans have tasks' ($planNoTask.Count -eq 0) ($planNoTask -join ', ')
$phases = Get-Content (Join-Path $gov 'plans/DEVELOPMENT_PHASES.md') -Raw
$phaseFields = @('Objectives', 'Scope', 'Dependencies', 'Skills', 'Tasks', 'Acceptance criteria', 'Testing', 'Deliverables', 'Completion')
$phaseProblems = foreach ($p in $plans) {
    $sec = ([regex]::Match($phases, "(?ms)^## $p .*?(?=^## PLAN-|\z)")).Value
    if (-not $sec) { "$p missing"; continue }
    $phaseFields | Where-Object { $sec -notmatch "\*\*$([regex]::Escape($_))\*\*" } | ForEach-Object { "$p no $_" }
}
Add-Check 'Plans' 'Every phase documents objectives..completion' (@($phaseProblems).Count -eq 0) (@($phaseProblems) -join ', ')
$mapping = Get-Content (Join-Path $gov 'plans/PLAN_SKILL_MAPPING.md') -Raw
$mapProblems = foreach ($t in $tasks) {
    $row = ([regex]::Match($mapping, "(?m)^\| $($t.Task) \| (PLAN-\d{3}) \| (.*?) \|$"))
    if (-not $row.Success) { "$($t.Task) not in mapping"; continue }
    $ms = @($row.Groups[2].Value -split ',' | ForEach-Object { $_.Trim() })
    if ($row.Groups[1].Value -ne $t.Plan -or (Compare-Object ($ms | Sort-Object) ($t.Skills | Sort-Object))) { "$($t.Task) mapping differs from registry" }
}
Add-Check 'Plan-to-skill' 'PLAN_SKILL_MAPPING task table matches registry' (@($mapProblems).Count -eq 0) (@($mapProblems) -join ', ')
$inProgress = @($tasks | Where-Object { $_.Status -ne 'pending' })
Add-Check 'Plans' 'No task started (all pending)' ($inProgress.Count -eq 0) (($inProgress.Task) -join ', ')

# 4. skills completeness
$sections = @('Purpose', 'When to use', 'Required knowledge', 'Technical standards', 'Project conventions', 'Allowed operations', 'Prohibited operations', 'Implementation guidelines', 'Testing requirements', 'Validation checklist', 'Related plans', 'Related tasks')
$skillProblems = foreach ($sk in $skills) {
    $txt = Get-Content (Join-Path $gov "skills/$sk/SKILL.md") -Raw
    if ($txt -notmatch "(?m)^name:\s*$sk\s*$") { "$sk frontmatter name" }
    if ($txt -notmatch "(?m)^# Skill: $sk") { "$sk title" }
    $sections | Where-Object { $txt -notmatch "(?m)^## $([regex]::Escape($_))\s*$" } | ForEach-Object { "$sk no '$_'" }
    $usedBy = @($tasks | Where-Object { $_.Skills -contains $sk }).Count
    if ($usedBy -eq 0) { "$sk unused by any task" }
}
Add-Check 'Skills' '10 skills with all 13 required elements, each used by a task' (@($skillProblems).Count -eq 0) (@($skillProblems) -join ', ')

# 5. architecture
$adr = Get-Content (Join-Path $gov 'architecture/ARCHITECTURE_DECISIONS.md') -Raw
$adrIds = [regex]::Matches($adr, '(?m)^## (ADR-\d{3})') | ForEach-Object { $_.Groups[1].Value }
$adrProblems = foreach ($id in $adrIds) {
    $sec = ([regex]::Match($adr, "(?ms)^## $id .*?(?=^## ADR-|\z)")).Value
    @('Status', 'Context', 'Decision', 'Alternatives', 'Consequences') | Where-Object { $sec -notmatch "\*\*$_\*\*" } | ForEach-Object { "$id no $_" }
}
Add-Check 'Architecture' "$(@($adrIds).Count) ADRs with ID/status/context/decision/alternatives/consequences" (@($adrProblems).Count -eq 0 -and @($adrIds).Count -ge 10) (@($adrProblems) -join ', ')
$allDocs = Get-ChildItem $gov -Recurse -Filter *.md | ForEach-Object { Get-Content $_.FullName -Raw }
$refs = [regex]::Matches(($allDocs -join "`n"), 'ADR-\d{3}') | ForEach-Object { $_.Value } | Sort-Object -Unique
$dangling = @($refs | Where-Object { $_ -notin $adrIds })
Add-Check 'Architecture' 'Every referenced ADR exists' ($dangling.Count -eq 0) ($dangling -join ', ')
$dbDoc = Get-Content (Join-Path $gov 'architecture/DATABASE_ARCHITECTURE.md') -Raw
$reqTables = @('tickets', 'ticket_categories', 'ticket_tags', 'tags', 'ticket_status_history', 'ticket_comments', 'ticket_investigations', 'ticket_investigation_sessions', 'ticket_resolution_cycles', 'ticket_resolutions', 'ticket_priorities', 'sla_policies', 'sla_calendars', 'sla_tracking', 'ticket_time_entries', 'analysts', 'performance_metrics', 'performance_snapshots', 'knowledge_articles', 'knowledge_article_tags', 'ticket_attachments', 'favorites', 'audit_logs')
$noTable = @($reqTables | Where-Object { $dbDoc -notmatch "\b$_\b" })
Add-Check 'Architecture' 'All 23 required tables of Doc §4 covered' ($noTable.Count -eq 0) ($noTable -join ', ')

# 6. agent governance
$agents = Get-Content (Join-Path $root 'AGENTS.md') -Raw
$must = @('PRIMARY_PROJECT_ENGINEER', 'No Git', 'No destructive commands', 'Project boundary', 'Single agent', 'One task per execution', 'Plan attached to skill', 'TASK_REGISTRY.md', 'AGENT_RESTRICTIONS.md', 'hooks', 'SECURITY')
$absent = @($must | Where-Object { $agents -notmatch [regex]::Escape($_) })
Add-Check 'Agents' 'AGENTS.md references all mandatory topics' ($absent.Count -eq 0) ($absent -join ', ')
Add-Check 'Agents' 'CLAUDE.md imports AGENTS.md' ((Get-Content (Join-Path $root 'CLAUDE.md') -Raw) -match '(?m)^@AGENTS\.md')

# 7. gitignore
$gi = Get-Content (Join-Path $root '.gitignore')
$needed = @('.project-governance/', '.agents/', '.codex/', '.claude/', '.plans/', '.task-state/', '.agent-state/', 'settings.json')
$giMissing = @($needed | Where-Object { $_ -notin $gi })
Add-Check 'Gitignore' 'Required exclusions present' ($giMissing.Count -eq 0) ($giMissing -join ', ')
$dangerous = @($gi | Where-Object { $_ -match '^(backend/?|frontend/?|tests/?|database/?|Doc/?|\*\.java|\*\.sql|\*\.ts|\*\.tsx|README\.md|AGENTS\.md|db/)$' })
Add-Check 'Gitignore' 'Application code, migrations, tests and docs not ignored' ($dangerous.Count -eq 0) ($dangerous -join ', ')

# 8. boundary and no implementation
$appFiles = @(Get-ChildItem $root -Recurse -File -Force -ErrorAction SilentlyContinue | Where-Object {
    $_.FullName -notmatch '\\\.git\\' -and $_.FullName -notmatch '\\\.project-governance\\' -and $_.Extension -in @('.java', '.ts', '.tsx', '.sql', '.xml', '.yml', '.yaml', '.jsx', '.js', '.properties') })
Add-Check 'Boundary' 'No application code, migrations or build files created' ($appFiles.Count -eq 0) (($appFiles.FullName) -join ', ')
$appDirs = @('backend', 'frontend', 'database', 'infrastructure', 'tests') | Where-Object { Test-Path (Join-Path $root $_) }
Add-Check 'Boundary' 'Application folders not created yet (created by TASK-001..003)' (@($appDirs).Count -eq 0) ($appDirs -join ', ')
$links = @(Get-ChildItem $root -Recurse -Force -ErrorAction SilentlyContinue | Where-Object { $_.FullName -notmatch '\\\.git\\' -and ($_.Attributes -band [IO.FileAttributes]::ReparsePoint) })
Add-Check 'Boundary' 'No symbolic links or junctions in the project' ($links.Count -eq 0) (($links.FullName) -join ', ')

$checks | Format-Table Area, Check, Pass, Detail -AutoSize -Wrap | Out-String -Width 220 | Write-Output
$failed = @($checks | Where-Object { -not $_.Pass })
Write-Output ("Governance validation: {0} checks, {1} passed, {2} failed" -f $checks.Count, ($checks.Count - $failed.Count), $failed.Count)
if ($failed.Count -gt 0) { exit 1 } else { exit 0 }
