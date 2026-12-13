#Requires -Version 7.2
<#
  Executable verification of the PITSCC governance hooks.
  Builds an isolated sandbox project under .project-governance/state/test-sandbox/ (inside the
  project; re-used on every run, never deleted), feeds Claude Code hook JSON into the real hook
  scripts and checks exit codes (0 = allowed, 2 = blocked).
  Usage (from project root):  pwsh -NoProfile -File .project-governance/hooks/tests/Test-Hooks.ps1
#>
$ErrorActionPreference = 'Stop'
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..'))
$sandbox = Join-Path $projectRoot '.project-governance\state\test-sandbox'

# ---------- sandbox (copy of governance needed by hooks; overwritten each run)
$dirs = @('.project-governance\configuration', '.project-governance\plans', '.project-governance\skills',
          '.project-governance\hooks\scripts\lib', '.project-governance\state', 'backend')
foreach ($d in $dirs) { $p = Join-Path $sandbox $d; if (-not (Test-Path $p)) { [void](New-Item -ItemType Directory -Path $p) } }
Copy-Item (Join-Path $projectRoot 'AGENTS.md') (Join-Path $sandbox 'AGENTS.md') -Force
Copy-Item (Join-Path $projectRoot '.project-governance\configuration\*') (Join-Path $sandbox '.project-governance\configuration') -Force
Copy-Item (Join-Path $projectRoot '.project-governance\plans\TASK_REGISTRY.md') (Join-Path $sandbox '.project-governance\plans') -Force
Copy-Item (Join-Path $projectRoot '.project-governance\skills\*') (Join-Path $sandbox '.project-governance\skills') -Recurse -Force
Copy-Item (Join-Path $projectRoot '.project-governance\hooks\scripts\*') (Join-Path $sandbox '.project-governance\hooks\scripts') -Recurse -Force
Set-Content -LiteralPath (Join-Path $sandbox 'backend\existing.txt') -Value 'existing file'
$activeTask = Join-Path $sandbox '.project-governance\state\active-task.json'
$changeLog = Join-Path $sandbox '.project-governance\state\change-log.jsonl'
$registry = Join-Path $sandbox '.project-governance\plans\TASK_REGISTRY.md'
if (Test-Path $changeLog) { [System.IO.File]::WriteAllText($changeLog, '') }
# previous sandbox task file is archived (renamed), never deleted
if (Test-Path $activeTask) { Rename-Item -LiteralPath $activeTask -NewName ('active-task.run-{0:yyyyMMddHHmmssfff}.json' -f (Get-Date)) }

$env:CLAUDE_PROJECT_DIR = $sandbox
$scripts = Join-Path $sandbox '.project-governance\hooks\scripts'
$results = [System.Collections.Generic.List[object]]::new()

function Invoke-Hook([string]$Script, [hashtable]$Payload) {
    $json = $Payload | ConvertTo-Json -Depth 6 -Compress
    $stderrFile = Join-Path $sandbox '.project-governance\state\last-stderr.txt'
    $out = $json | pwsh -NoProfile -NonInteractive -File (Join-Path $scripts $Script) 2> $stderrFile
    return @{ Code = $LASTEXITCODE; Out = ($out -join "`n"); Err = (Get-Content -LiteralPath $stderrFile -Raw) }
}
function Test-Case([string]$Name, [int]$Expected, [string]$Tool, [hashtable]$ToolInput) {
    $r = Invoke-Hook 'pre-tool-use.ps1' @{ hook_event_name = 'PreToolUse'; tool_name = $Tool; tool_input = $ToolInput; cwd = $sandbox }
    $ok = ($r.Code -eq $Expected)
    $results.Add([pscustomobject]@{ Case = $Name; Expected = $Expected; Actual = $r.Code; Pass = $ok; Detail = (($r.Err ?? '') -split "`n")[0] })
}
function Set-ActiveTask([hashtable]$Task) { [System.IO.File]::WriteAllText($activeTask, ($Task | ConvertTo-Json -Depth 6)) }
function New-Task([string]$Status = 'in_progress', [string[]]$Skills = @('java-springboot', 'security'), [string]$Id = 'TASK-001') {
    return @{
        task_id = $Id; plan_id = 'PLAN-001'; title = 'Create backend Maven skeleton'; skills = $Skills
        authorized_by = 'owner'; authorized_at = '2026-12-14T09:00:00Z'; status = $Status
        allowed_paths = @('backend/**'); prohibited_paths = @('frontend/**', 'backend/src/main/resources/db/**'); overwrite_allowed = @()
        acceptance_criteria = @(@{ id = 'AC-1'; text = 'mvnw verify passes'; met = $false; evidence = '' })
        tests_executed = @(); evidence = @(); blockers = @()
    }
}

# ---------- A. no active task
Test-Case 'git status (bash)'                    2 'Bash' @{ command = 'git status' }
Test-Case 'git log (powershell)'                 2 'PowerShell' @{ command = 'git log --oneline' }
Test-Case 'indirect git via bash -c'             2 'Bash' @{ command = 'bash -c "git push origin main"' }
Test-Case 'indirect git via cmd /c'              2 'PowerShell' @{ command = 'cmd /c git commit -m x' }
Test-Case 'indirect git via variable'            2 'PowerShell' @{ command = "`$c='git'; & `$c status" }
Test-Case 'git inside subshell'                  2 'Bash' @{ command = 'echo $(git rev-parse HEAD)' }
Test-Case 'rm -rf'                               2 'Bash' @{ command = 'rm -rf backend' }
Test-Case 'Remove-Item'                          2 'PowerShell' @{ command = 'Remove-Item -Recurse backend' }
Test-Case 'Remove-Item in script block'          2 'PowerShell' @{ command = 'Get-ChildItem | ForEach-Object { Remove-Item $_ }' }
Test-Case 'del alias'                            2 'PowerShell' @{ command = 'del AGENTS.md' }
Test-Case 'find -delete'                         2 'Bash' @{ command = 'find . -name "*.tmp" -delete' }
Test-Case 'xargs rm'                             2 'Bash' @{ command = 'ls | xargs rm' }
Test-Case 'truncate'                             2 'Bash' @{ command = 'truncate -s 0 AGENTS.md' }
Test-Case 'overwrite redirect'                   2 'Bash' @{ command = 'echo hi > AGENTS.md' }
Test-Case 'Set-Content overwrite'                2 'PowerShell' @{ command = 'Set-Content AGENTS.md x' }
Test-Case 'absolute path outside project'        2 'PowerShell' @{ command = 'Get-Content C:\Windows\win.ini' }
Test-Case 'parent path outside project'          2 'Bash' @{ command = 'cat ../../../../outside.txt' }
Test-Case 'cd outside project'                   2 'Bash' @{ command = 'cd .. && ls' }
Test-Case 'home path'                            2 'Bash' @{ command = 'ls ~/.claude' }
Test-Case 'global npm install'                   2 'Bash' @{ command = 'npm install -g typescript' }
Test-Case 'curl outbound'                        2 'Bash' @{ command = 'curl https://example.com' }
Test-Case 'Invoke-WebRequest outbound'           2 'PowerShell' @{ command = 'Invoke-WebRequest https://example.com' }
Test-Case 'iex'                                  2 'PowerShell' @{ command = 'iex "Get-Date"' }
Test-Case 'Start-Process'                        2 'PowerShell' @{ command = 'Start-Process notepad' }
Test-Case 'encoded powershell'                   2 'PowerShell' @{ command = 'pwsh -EncodedCommand ZwBpAHQA' }
Test-Case 'unknown executable rejected'          2 'Bash' @{ command = 'someunknowntool --flag' }
Test-Case 'setx global env'                      2 'PowerShell' @{ command = 'setx PATH x' }
Test-Case 'env var change'                       2 'PowerShell' @{ command = "`$env:PATH = 'x'" }
Test-Case 'docker prune'                         2 'PowerShell' @{ command = 'docker system prune -f' }
Test-Case 'unapproved script'                    2 'PowerShell' @{ command = './scripts/cleanup.ps1' }
Test-Case 'mkdir without task'                   2 'Bash' @{ command = 'mkdir backend/src' }
Test-Case 'mvn without task'                     2 'Bash' @{ command = 'mvn -v' }
Test-Case 'read-only listing allowed'            0 'PowerShell' @{ command = 'Get-ChildItem .project-governance' }
Test-Case 'read-only chain allowed'              0 'Bash' @{ command = 'ls -la && cat AGENTS.md | grep rules' }
Test-Case 'read-only pipeline allowed'           0 'PowerShell' @{ command = 'Get-Content AGENTS.md | Select-String rules' }
Test-Case 'java -version allowed'                0 'Bash' @{ command = 'java -version 2>&1' }
Test-Case 'governance tests script allowed'      0 'PowerShell' @{ command = 'pwsh -NoProfile -File .project-governance/hooks/tests/Test-Hooks.ps1' }
Test-Case 'Write app file without task'          2 'Write' @{ file_path = (Join-Path $sandbox 'backend\App.java'); content = 'class App {}' }
Test-Case 'Write state file without task'        0 'Write' @{ file_path = (Join-Path $sandbox '.project-governance\state\notes.json'); content = '{}' }
Test-Case 'Write outside project'                2 'Write' @{ file_path = 'C:\Windows\Temp\x.txt'; content = 'x' }
Test-Case 'Write user-level config'              2 'Write' @{ file_path = (Join-Path $HOME '.claude\settings.json'); content = '{}' }
Test-Case 'Edit protected AGENTS.md'             2 'Edit' @{ file_path = (Join-Path $sandbox 'AGENTS.md'); old_string = 'a'; new_string = 'b' }
Test-Case 'Write inside .git'                    2 'Write' @{ file_path = (Join-Path $sandbox '.git\config'); content = 'x' }
Test-Case 'Agent tool (subagent) blocked'        2 'Agent' @{ prompt = 'do work'; description = 'x' }
Test-Case 'Task tool blocked'                    2 'Task' @{ prompt = 'do work' }
Test-Case 'Worktree tool blocked'                2 'EnterWorktree' @{ }
Test-Case 'Desktop Commander write blocked'      2 'mcp__Desktop_Commander__write_file' @{ path = 'x'; content = 'y' }
Test-Case 'windows-mcp PowerShell blocked'       2 'mcp__windows-mcp__PowerShell' @{ command = 'ls' }
Test-Case 'Read tool not intercepted'            0 'Read' @{ file_path = (Join-Path $sandbox 'AGENTS.md') }

# ---------- B. invalid active tasks
Set-ActiveTask (New-Task -Skills @('nonexistent-skill'))
Test-Case 'task with missing skill blocks writes' 2 'Write' @{ file_path = (Join-Path $sandbox 'backend\App.java'); content = 'class App {}' }
Set-ActiveTask (New-Task -Id 'TASK-999')
Test-Case 'task not in registry blocks writes'    2 'Write' @{ file_path = (Join-Path $sandbox 'backend\App.java'); content = 'class App {}' }
[System.IO.File]::WriteAllText($activeTask, '{ "task_id": "TASK-001" }')
Test-Case 'schema-invalid active task blocks'     2 'Write' @{ file_path = (Join-Path $sandbox 'backend\App.java'); content = 'class App {}' }

# ---------- C. valid active task TASK-001 (allowed backend/**)
Set-ActiveTask (New-Task)
Test-Case 'Write allowed path'                   0 'Write' @{ file_path = (Join-Path $sandbox 'backend\pom.xml'); content = '<project/>' }
Test-Case 'Write outside allowed paths'          2 'Write' @{ file_path = (Join-Path $sandbox 'frontend\src\x.ts'); content = 'export {}' }
Test-Case 'Write prohibited path'                2 'Write' @{ file_path = (Join-Path $sandbox 'backend\src\main\resources\db\migration\V1__x.sql'); content = 'select 1' }
Test-Case 'Write protected governance path'      2 'Write' @{ file_path = (Join-Path $sandbox '.project-governance\architecture\X.md'); content = 'x' }
Test-Case 'Full overwrite of existing file'      2 'Write' @{ file_path = (Join-Path $sandbox 'backend\existing.txt'); content = 'new' }
Test-Case 'Edit existing file allowed'           0 'Edit' @{ file_path = (Join-Path $sandbox 'backend\existing.txt'); old_string = 'existing'; new_string = 'edited' }
Test-Case 'Secret in yml blocked'                2 'Write' @{ file_path = (Join-Path $sandbox 'backend\application.yml'); content = "spring:`n  datasource:`n    password: SuperSecret123" }
Test-Case 'Env placeholder in yml allowed'       0 'Write' @{ file_path = (Join-Path $sandbox 'backend\application-local.yml'); content = "spring:`n  datasource:`n    password: `${DB_PASSWORD}" }
Test-Case 'Private key blocked'                  2 'Write' @{ file_path = (Join-Path $sandbox 'backend\key.txt'); content = "-----BEGIN RSA PRIVATE KEY-----`nabc" }
Test-Case 'Java this.password assignment ok'     0 'Write' @{ file_path = (Join-Path $sandbox 'backend\User.java'); content = 'class User { String password; User(String password) { this.password = password; } }' }
Test-Case 'EasyVista client class blocked'       2 'Write' @{ file_path = (Join-Path $sandbox 'backend\EvClient.java'); content = 'public class EasyVistaApiClient {}' }
Test-Case 'EasyVista URL blocked'                2 'Edit' @{ file_path = (Join-Path $sandbox 'backend\existing.txt'); old_string = 'x'; new_string = 'String u = "https://acme.easyvista.com/api";' }
Test-Case 'EasyVistaReference value object ok'   0 'Write' @{ file_path = (Join-Path $sandbox 'backend\EasyVistaReference.java'); content = 'public record EasyVistaReference(String value) {}' }
Test-Case 'mvn verify with task allowed'         0 'Bash' @{ command = 'mvn -q verify' }
Test-Case 'mvn flyway:clean blocked'             2 'Bash' @{ command = 'mvn flyway:clean' }
Test-Case 'mkdir in scope allowed'               0 'Bash' @{ command = 'mkdir backend/src' }
Test-Case 'mkdir out of scope blocked'           2 'Bash' @{ command = 'mkdir frontend' }
Test-Case 'New-Item -Force blocked'              2 'PowerShell' @{ command = 'New-Item -ItemType File backend/x.txt -Force' }
Test-Case 'append redirect in scope allowed'     0 'Bash' @{ command = 'echo line >> backend/notes.log' }
Test-Case 'npx approved tool allowed'            0 'PowerShell' @{ command = 'npx shadcn@latest add button' }
Test-Case 'npx unapproved package blocked'       2 'PowerShell' @{ command = 'npx random-package-xyz' }
Test-Case 'registry rewrite blocked'             2 'Write' @{ file_path = $registry; content = 'x' }
Test-Case 'registry status edit allowed'         0 'Edit' @{ file_path = $registry; old_string = 'a'; new_string = 'b' }

# ---------- D. post-tool-use, stop (task completion) and session-start hooks
$r = Invoke-Hook 'post-tool-use.ps1' @{ hook_event_name = 'PostToolUse'; tool_name = 'Write'; tool_input = @{ file_path = (Join-Path $sandbox 'backend\pom.xml') }; cwd = $sandbox }
$logged = (Test-Path $changeLog) -and ((Get-Content $changeLog -Raw) -match '"path":"backend/pom.xml"')
$results.Add([pscustomobject]@{ Case = 'post-tool-use records change'; Expected = 0; Actual = $r.Code; Pass = ($r.Code -eq 0 -and $logged); Detail = '' })

$r = Invoke-Hook 'stop-validate-task.ps1' @{ hook_event_name = 'Stop'; stop_hook_active = $false }
$results.Add([pscustomobject]@{ Case = 'stop: in_progress task not validated'; Expected = 0; Actual = $r.Code; Pass = ($r.Code -eq 0); Detail = '' })

Set-ActiveTask (New-Task -Status 'completed')
$r = Invoke-Hook 'stop-validate-task.ps1' @{ hook_event_name = 'Stop'; stop_hook_active = $false }
$results.Add([pscustomobject]@{ Case = 'stop: completed without evidence blocked'; Expected = 2; Actual = $r.Code; Pass = ($r.Code -eq 2); Detail = (($r.Err ?? '') -split "`n")[1] })

$r = Invoke-Hook 'stop-validate-task.ps1' @{ hook_event_name = 'Stop'; stop_hook_active = $true }
$results.Add([pscustomobject]@{ Case = 'stop: loop guard (stop_hook_active)'; Expected = 0; Actual = $r.Code; Pass = ($r.Code -eq 0); Detail = '' })

$done = New-Task -Status 'completed'
$done.acceptance_criteria = @(@{ id = 'AC-1'; text = 'mvnw verify passes'; met = $true; evidence = 'BUILD SUCCESS' })
$done.tests_executed = @(@{ command = './mvnw verify'; exit_code = 0; summary = 'Tests run: 3, Failures: 0, Errors: 0, Skipped: 0'; executed_at = '2026-12-14T10:00:00Z' })
$done.evidence = @('mvnw verify output captured')
Set-ActiveTask $done
$r = Invoke-Hook 'stop-validate-task.ps1' @{ hook_event_name = 'Stop'; stop_hook_active = $false }
$results.Add([pscustomobject]@{ Case = 'stop: evidence ok but registry not updated'; Expected = 2; Actual = $r.Code; Pass = ($r.Code -eq 2); Detail = (($r.Err ?? '') -split "`n")[1] })

$text = Get-Content -LiteralPath $registry -Raw
$text = [regex]::Replace($text, '(?s)(task_id: TASK-001\r?\n.*?status: )pending', '${1}completed', 1)
[System.IO.File]::WriteAllText($registry, $text)
$r = Invoke-Hook 'stop-validate-task.ps1' @{ hook_event_name = 'Stop'; stop_hook_active = $false }
$results.Add([pscustomobject]@{ Case = 'stop: fully evidenced completion accepted'; Expected = 0; Actual = $r.Code; Pass = ($r.Code -eq 0); Detail = (($r.Err ?? '') -split "`n")[1] })

[System.IO.File]::AppendAllText($changeLog, '{"ts":"2026-12-14T10:00:00Z","task_id":"TASK-001","tool":"Write","path":"frontend/src/x.ts"}' + [Environment]::NewLine)
$r = Invoke-Hook 'stop-validate-task.ps1' @{ hook_event_name = 'Stop'; stop_hook_active = $false }
$results.Add([pscustomobject]@{ Case = 'stop: out-of-scope change detected'; Expected = 2; Actual = $r.Code; Pass = ($r.Code -eq 2); Detail = (($r.Err ?? '') -split "`n")[1] })

$r = Invoke-Hook 'session-start.ps1' @{ hook_event_name = 'SessionStart'; source = 'startup' }
$ctxOk = $false; try { $ctxOk = (($r.Out | ConvertFrom-Json).hookSpecificOutput.additionalContext -match 'PRIMARY_PROJECT_ENGINEER') } catch { }
$results.Add([pscustomobject]@{ Case = 'session-start injects governance context'; Expected = 0; Actual = $r.Code; Pass = ($r.Code -eq 0 -and $ctxOk); Detail = '' })

# ---------- E. fail-safe: broken settings must block
$settingsFile = Join-Path $sandbox '.project-governance\configuration\settings.json'
[System.IO.File]::WriteAllText($settingsFile, '{ "broken": true }')
Test-Case 'fail-safe: invalid settings blocks everything' 2 'Bash' @{ command = 'ls' }
Copy-Item (Join-Path $projectRoot '.project-governance\configuration\settings.json') $settingsFile -Force

# ---------- report
$results | Format-Table Case, Expected, Actual, Pass, Detail -AutoSize | Out-String -Width 250 | Write-Output
$failed = @($results | Where-Object { -not $_.Pass })
Write-Output ("Hook tests: {0} total, {1} passed, {2} failed" -f $results.Count, ($results.Count - $failed.Count), $failed.Count)
if ($failed.Count -gt 0) { exit 1 } else { exit 0 }
