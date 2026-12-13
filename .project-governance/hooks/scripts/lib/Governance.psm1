#Requires -Version 7.2
<#
  PITSCC governance library used by the Claude Code project hooks.
  Source of truth: .project-governance/configuration/settings.json
  Policy documents: .project-governance/hooks/*.md
  Every public function either returns a decision or throws. Callers convert exceptions into a
  blocking result (fail-safe policy).
#>
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# ---------------------------------------------------------------- root & settings

function Get-GovRoot {
    $root = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..\..'))
    $root = $root.TrimEnd('\', '/')
    foreach ($marker in @('.project-governance\configuration\settings.json', 'AGENTS.md')) {
        if (-not (Test-Path -LiteralPath (Join-Path $root $marker))) {
            throw "Project root verification failed: marker '$marker' not found under '$root'."
        }
    }
    if ($env:CLAUDE_PROJECT_DIR) {
        $declared = [System.IO.Path]::GetFullPath($env:CLAUDE_PROJECT_DIR).TrimEnd('\', '/')
        if (-not [string]::Equals($declared, $root, [System.StringComparison]::OrdinalIgnoreCase)) {
            throw "Project root mismatch: CLAUDE_PROJECT_DIR='$declared' but governance root is '$root'."
        }
    }
    return $root
}

function Get-GovSettings([string]$Root) {
    $path = Join-Path $Root '.project-governance\configuration\settings.json'
    $schema = Join-Path $Root '.project-governance\configuration\settings.schema.json'
    $raw = Get-Content -LiteralPath $path -Raw
    if (-not (Test-Json -Json $raw -SchemaFile $schema -ErrorAction SilentlyContinue)) {
        throw "Governance settings.json does not validate against settings.schema.json."
    }
    return ($raw | ConvertFrom-Json -AsHashtable)
}

# ---------------------------------------------------------------- paths

function ConvertTo-WindowsPath([string]$Path) {
    if ($Path -match '^/([a-zA-Z])(/.*)?$') {
        $rest = if ($Matches[2]) { $Matches[2] } else { '/' }
        return ($Matches[1].ToUpper() + ':' + $rest).Replace('/', '\')
    }
    return $Path
}

function Resolve-GovPath([string]$Path, [string]$BaseDir) {
    $p = ConvertTo-WindowsPath $Path.Trim().Trim('"', "'")
    if (-not [System.IO.Path]::IsPathRooted($p)) { $p = Join-Path $BaseDir $p }
    return [System.IO.Path]::GetFullPath($p).TrimEnd('\', '/')
}

function Test-InsideRoot([string]$FullPath, [string]$Root) {
    if ([string]::Equals($FullPath, $Root, [System.StringComparison]::OrdinalIgnoreCase)) { return $true }
    return $FullPath.StartsWith($Root + '\', [System.StringComparison]::OrdinalIgnoreCase)
}

function Get-RelPath([string]$FullPath, [string]$Root) {
    if ([string]::Equals($FullPath, $Root, [System.StringComparison]::OrdinalIgnoreCase)) { return '.' }
    return $FullPath.Substring($Root.Length + 1).Replace('\', '/')
}

function Test-EscapingLink([string]$FullPath, [string]$Root) {
    # Any existing path component (from root to target) that is a reparse point (symlink,
    # junction) is rejected unless it resolves inside the project.
    $rel = Get-RelPath $FullPath $Root
    if ($rel -eq '.') { return $false }
    $current = $Root
    foreach ($part in $rel.Split('/')) {
        $current = Join-Path $current $part
        if (-not (Test-Path -LiteralPath $current)) { break }
        $item = Get-Item -LiteralPath $current -Force
        if ($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) {
            $target = $item.LinkTarget
            if (-not $target) { return $true }
            $resolved = Resolve-GovPath $target (Split-Path $current -Parent)
            if (-not (Test-InsideRoot $resolved $Root)) { return $true }
        }
    }
    return $false
}

function Convert-GlobToRegex([string]$Glob) {
    $g = $Glob.Replace('\', '/')
    if ($g.StartsWith('./')) { $g = $g.Substring(2) }
    $sb = [System.Text.StringBuilder]::new('^')
    $i = 0
    while ($i -lt $g.Length) {
        $c = $g[$i]
        if ($c -eq '*') {
            if ($i + 1 -lt $g.Length -and $g[$i + 1] -eq '*') {
                if ($i + 2 -lt $g.Length -and $g[$i + 2] -eq '/') { [void]$sb.Append('(?:.*/)?'); $i += 3; continue }
                [void]$sb.Append('.*'); $i += 2; continue
            }
            [void]$sb.Append('[^/]*'); $i++; continue
        }
        if ($c -eq '?') { [void]$sb.Append('[^/]'); $i++; continue }
        [void]$sb.Append([regex]::Escape([string]$c)); $i++
    }
    [void]$sb.Append('$')
    return $sb.ToString()
}

function Test-GlobMatch([string]$RelPath, [string[]]$Globs) {
    foreach ($g in @($Globs)) {
        if (-not $g) { continue }
        if ($RelPath -match ('(?i)' + (Convert-GlobToRegex $g))) { return $true }
    }
    return $false
}

# ---------------------------------------------------------------- task state

function Get-ActiveTask([string]$Root, $Settings) {
    $file = Join-Path $Root ($Settings.task_policy.active_task_file.Replace('/', '\'))
    if (-not (Test-Path -LiteralPath $file)) { return $null }
    $raw = Get-Content -LiteralPath $file -Raw
    $schemaRel = $Settings.task_policy.active_task_schema
    if ($schemaRel) {
        $schema = Join-Path $Root ($schemaRel.Replace('/', '\'))
        if (-not (Test-Json -Json $raw -SchemaFile $schema -ErrorAction SilentlyContinue)) {
            throw "active-task.json does not validate against active-task.schema.json."
        }
    }
    return ($raw | ConvertFrom-Json -AsHashtable)
}

function Get-RegistryTasks([string]$Root, $Settings) {
    $file = Join-Path $Root ($Settings.task_policy.task_registry_file.Replace('/', '\'))
    $text = Get-Content -LiteralPath $file -Raw
    $tasks = @{}
    $rx = [regex]'(?ms)^plan_id:\s*(?<plan>[A-Z]+-\d{3})\s*\r?\ntask_id:\s*(?<task>[A-Z]+-\d{3})\s*\r?\n.*?^status:\s*(?<status>\w+)'
    foreach ($m in $rx.Matches($text)) {
        $tasks[$m.Groups['task'].Value] = @{ plan = $m.Groups['plan'].Value; status = $m.Groups['status'].Value }
    }
    return $tasks
}

function Test-ActiveTaskValid([string]$Root, $Settings, $Task) {
    # Returns $null when valid, otherwise a reason string.
    if ($null -eq $Task) { return 'No active task. Only .project-governance/state/ may be written until the owner authorizes a task (see agents/TASK_EXECUTION_RULES.md).' }
    if ($Task.status -ne 'in_progress') { return "Active task $($Task.task_id) has status '$($Task.status)'; changes require status 'in_progress'." }
    $registry = Get-RegistryTasks $Root $Settings
    if (-not $registry.Contains($Task.task_id)) { return "Task $($Task.task_id) is not registered in TASK_REGISTRY.md." }
    if ($registry[$Task.task_id].plan -ne $Task.plan_id) { return "Task $($Task.task_id) belongs to $($registry[$Task.task_id].plan), not $($Task.plan_id)." }
    $inProgress = @($registry.Keys | Where-Object { $registry[$_].status -eq 'in_progress' -and $_ -ne $Task.task_id })
    if ($inProgress.Count -gt 0) { return "Another task is in progress in TASK_REGISTRY.md: $($inProgress -join ', '). Maximum active tasks is 1." }
    if (@($Task.skills).Count -lt 1) { return "Task $($Task.task_id) has no associated skill (task-to-skill is mandatory)." }
    $skillsDir = Join-Path $Root ($Settings.task_policy.skills_directory.Replace('/', '\'))
    foreach ($s in @($Task.skills)) {
        if (-not (Test-Path -LiteralPath (Join-Path $skillsDir "$s\SKILL.md"))) { return "Skill '$s' of task $($Task.task_id) does not exist (missing skills/$s/SKILL.md)." }
    }
    return $null
}

# ---------------------------------------------------------------- write authorization

function Test-WriteAllowed {
    param([string]$Root, $Settings, [string]$FullPath, [string]$Tool, [bool]$IsOverwrite)
    # Returns $null when allowed, otherwise the reason.
    if (-not (Test-InsideRoot $FullPath $Root)) { return "Path '$FullPath' is outside the project root." }
    if (Test-EscapingLink $FullPath $Root) { return "Path '$FullPath' goes through a symbolic link or junction (escaping links are prohibited)." }
    $rel = Get-RelPath $FullPath $Root
    if ($rel -eq '.') { return 'Writing the project root itself is not allowed.' }
    if (Test-GlobMatch $rel @('.git', '.git/**')) { return 'Writes inside .git are prohibited (Git operations are prohibited).' }

    if (Test-GlobMatch $rel $Settings.task_policy.always_writable_paths) { return $null }

    $task = Get-ActiveTask $Root $Settings
    $taskProblem = Test-ActiveTaskValid $Root $Settings $task
    if ($taskProblem) { return $taskProblem }

    $registryRel = $Settings.task_policy.task_registry_file
    if ($Settings.task_policy.registry_editable_during_active_task -and $rel -ieq $registryRel) {
        if ($Tool -in @('Edit', 'MultiEdit')) { return $null }
        return 'TASK_REGISTRY.md may only be changed with Edit (status updates), never rewritten.'
    }

    $isGov = $task.task_id.StartsWith($Settings.task_policy.governance_task_prefix)
    if (Test-GlobMatch $rel $Settings.protected_paths) {
        if (-not ($isGov -and (Test-GlobMatch $rel $task.allowed_paths))) {
            return "'$rel' is a protected governance path. Only an owner-authorized GOV- task listing it in allowed_paths may change it."
        }
    }
    if (Test-GlobMatch $rel @($task.prohibited_paths)) { return "'$rel' is in the prohibited_paths of $($task.task_id)." }
    if (-not (Test-GlobMatch $rel @($task.allowed_paths))) { return "'$rel' is outside the allowed_paths of $($task.task_id) ($(@($task.allowed_paths) -join ', '))." }
    if ($IsOverwrite) {
        $ow = if ($task.Contains('overwrite_allowed')) { @($task.overwrite_allowed) } else { @() }
        if (-not (Test-GlobMatch $rel $ow)) { return "'$rel' already exists. Full overwrite is prohibited; inspect it and use Edit, or list it in overwrite_allowed." }
    }
    return $null
}

function Test-ContentPolicy([string]$Root, $Settings, [string]$RelOrName, [string]$Content) {
    if ([string]::IsNullOrEmpty($Content)) { return $null }
    $max = $Settings.security_policy.max_write_size_bytes
    if ($max -and ([System.Text.Encoding]::UTF8.GetByteCount($Content) -gt $max)) { return "Content exceeds max_write_size_bytes ($max)." }
    $ext = [System.IO.Path]::GetExtension($RelOrName).ToLowerInvariant()
    $name = [System.IO.Path]::GetFileName($RelOrName).ToLowerInvariant()
    foreach ($p in $Settings.security_policy.secret_patterns) {
        $applies = @($p.applies_to)
        $ok = ($applies.Count -eq 0) -or ($applies -contains '*') -or ($applies -contains $ext) -or ($name -like '.env*' -and $applies -contains '.env')
        if ($ok -and [regex]::IsMatch($Content, $p.regex)) { return "Possible secret detected (rule '$($p.id)'). Use environment variables or placeholders." }
    }
    foreach ($p in $Settings.security_policy.forbidden_content_patterns) {
        if ([regex]::IsMatch($Content, $p.regex)) { return "Forbidden content (rule '$($p.id)'): $($p.reason)" }
    }
    return $null
}

# ---------------------------------------------------------------- command parsing

function Read-CommandStructure([string]$Command, [string]$Shell) {
    # Shell-aware tokenizer. Returns @{ Segments = list of @{Tokens; Redirects}; Inner = list of @{Text; Shell} }.
    $segments = [System.Collections.Generic.List[object]]::new()
    $inner = [System.Collections.Generic.List[object]]::new()
    $tokens = [System.Collections.Generic.List[string]]::new()
    $redirects = [System.Collections.Generic.List[object]]::new()
    $cur = [System.Text.StringBuilder]::new()
    $st = @{ h = $false }
    $escape = if ($Shell -eq 'powershell') { '`' } else { '\' }
    $i = 0; $n = $Command.Length

    $flushToken = {
        if ($st.h) { $tokens.Add($cur.ToString()); [void]$cur.Clear(); $st.h = $false }
    }
    $flushSegment = {
        & $flushToken
        if ($tokens.Count -gt 0 -or $redirects.Count -gt 0) {
            $segments.Add(@{ Tokens = @($tokens.ToArray()); Redirects = @($redirects.ToArray()) })
        }
        $tokens.Clear(); $redirects.Clear()
    }
    $captureBalanced = {
        param([int]$start, [char]$open, [char]$close)
        $depth = 0; $j = $start; $q = [char]0
        while ($j -lt $n) {
            $ch = $Command[$j]
            if ($q -ne [char]0) { if ($ch -eq $q) { $q = [char]0 } }
            elseif ($ch -eq '"' -or $ch -eq "'") { $q = $ch }
            elseif ($ch -eq $open) { $depth++ }
            elseif ($ch -eq $close) { $depth--; if ($depth -eq 0) { return $j } }
            $j++
        }
        throw "Unbalanced '$open' in command; cannot classify safely."
    }
    $readWord = {
        param([int]$start)
        $j = $start
        while ($j -lt $n -and [char]::IsWhiteSpace($Command[$j])) { $j++ }
        $w = [System.Text.StringBuilder]::new(); $q = [char]0
        while ($j -lt $n) {
            $ch = $Command[$j]
            if ($q -ne [char]0) { if ($ch -eq $q) { $q = [char]0 } else { [void]$w.Append($ch) }; $j++; continue }
            if ($ch -eq '"' -or $ch -eq "'") { $q = $ch; $j++; continue }
            if ([char]::IsWhiteSpace($ch) -or $ch -in @(';', '|', '&', '>', '<', ')')) { break }
            [void]$w.Append($ch); $j++
        }
        return @{ Word = $w.ToString(); End = $j }
    }

    while ($i -lt $n) {
        $c = $Command[$i]
        # quotes
        if ($c -eq "'") {
            $end = $Command.IndexOf("'", $i + 1)
            if ($end -lt 0) { throw 'Unterminated single quote; cannot classify safely.' }
            [void]$cur.Append($Command.Substring($i + 1, $end - $i - 1)); $st.h = $true; $i = $end + 1; continue
        }
        if ($c -eq '"') {
            $j = $i + 1
            while ($j -lt $n -and $Command[$j] -ne '"') {
                if ($Command[$j] -eq $escape -and $j + 1 -lt $n) { [void]$cur.Append($Command[$j + 1]); $j += 2; continue }
                if ($Command[$j] -eq '$' -and $j + 1 -lt $n -and $Command[$j + 1] -eq '(') {
                    $close = & $captureBalanced ($j + 1) '(' ')'
                    $inner.Add(@{ Text = $Command.Substring($j + 2, $close - $j - 2); Shell = $Shell })
                    [void]$cur.Append('__SUBST__'); $j = $close + 1; continue
                }
                if ($Shell -ne 'powershell' -and $Command[$j] -eq '`') {
                    $close = $Command.IndexOf('`', $j + 1); if ($close -lt 0) { throw 'Unterminated backtick substitution.' }
                    $inner.Add(@{ Text = $Command.Substring($j + 1, $close - $j - 1); Shell = $Shell })
                    $j = $close + 1; continue
                }
                [void]$cur.Append($Command[$j]); $j++
            }
            if ($j -ge $n) { throw 'Unterminated double quote; cannot classify safely.' }
            $st.h = $true; $i = $j + 1; continue
        }
        if ($c -eq $escape -and $i + 1 -lt $n) {
            if ($Command[$i + 1] -eq "`n" -or $Command[$i + 1] -eq "`r") { $i += 2; continue }
            [void]$cur.Append($Command[$i + 1]); $st.h = $true; $i += 2; continue
        }
        # substitutions and blocks
        if ($c -eq '$' -and $i + 1 -lt $n -and $Command[$i + 1] -eq '(') {
            $close = & $captureBalanced ($i + 1) '(' ')'
            $inner.Add(@{ Text = $Command.Substring($i + 2, $close - $i - 2); Shell = $Shell })
            [void]$cur.Append('__SUBST__'); $st.h = $true; $i = $close + 1; continue
        }
        if ($c -eq '@' -and $Shell -eq 'powershell' -and $i + 1 -lt $n -and $Command[$i + 1] -eq '(') {
            $close = & $captureBalanced ($i + 1) '(' ')'
            $inner.Add(@{ Text = $Command.Substring($i + 2, $close - $i - 2); Shell = $Shell })
            [void]$cur.Append('__SUBST__'); $st.h = $true; $i = $close + 1; continue
        }
        if ($c -eq '`' -and $Shell -ne 'powershell') {
            $close = $Command.IndexOf('`', $i + 1); if ($close -lt 0) { throw 'Unterminated backtick substitution.' }
            $inner.Add(@{ Text = $Command.Substring($i + 1, $close - $i - 1); Shell = $Shell })
            [void]$cur.Append('__SUBST__'); $st.h = $true; $i = $close + 1; continue
        }
        if (($c -eq '(' -or $c -eq '{') -and -not $st.h) {
            if ($c -eq '{' -and $Shell -ne 'powershell' -and $i -gt 0 -and $Command[$i - 1] -eq '$') { [void]$cur.Append($c); $st.h = $true; $i++; continue }
            $closeChar = if ($c -eq '(') { [char]')' } else { [char]'}' }
            $close = & $captureBalanced $i $c $closeChar
            $inner.Add(@{ Text = $Command.Substring($i + 1, $close - $i - 1); Shell = $Shell })
            [void]$cur.Append('__SUBST__'); $st.h = $true; $i = $close + 1; continue
        }
        if ($c -eq '{' -and $Shell -eq 'powershell') {
            $close = & $captureBalanced $i '{' '}'
            $inner.Add(@{ Text = $Command.Substring($i + 1, $close - $i - 1); Shell = $Shell })
            [void]$cur.Append('__BLOCK__'); $st.h = $true; $i = $close + 1; continue
        }
        # redirections
        if ($c -eq '>') {
            $prev = $cur.ToString()
            if ($prev -match '^(\d|\*)$') { [void]$cur.Clear(); $st.h = $false } else { & $flushToken }
            $op = '>'; $j = $i + 1
            if ($j -lt $n -and $Command[$j] -eq '>') { $op = '>>'; $j++ }
            if ($j -lt $n -and $Command[$j] -eq '&') {
                $w = & $readWord ($j + 1); $redirects.Add(@{ Op = $op; Target = '&' + $w.Word }); $i = $w.End; continue
            }
            $w = & $readWord $j
            if (-not $w.Word) { throw 'Redirection without target; cannot classify safely.' }
            $redirects.Add(@{ Op = $op; Target = $w.Word }); $i = $w.End; continue
        }
        if ($c -eq '<') {
            & $flushToken
            $w = & $readWord ($i + 1); $i = $w.End; continue
        }
        # separators
        if ($c -eq ';' -or $c -eq "`n" -or $c -eq "`r") { & $flushSegment; $i++; continue }
        if ($c -eq '|') { & $flushSegment; $i++; if ($i -lt $n -and $Command[$i] -eq '|') { $i++ }; continue }
        if ($c -eq '&') {
            if ($i + 1 -lt $n -and $Command[$i + 1] -eq '&') { & $flushSegment; $i += 2; continue }
            if ($Shell -eq 'powershell') { & $flushToken; $i++; continue }   # call operator
            & $flushSegment; $i++; continue                                     # background
        }
        if ([char]::IsWhiteSpace($c)) { & $flushToken; $i++; continue }
        [void]$cur.Append($c); $st.h = $true; $i++
    }
    & $flushSegment
    return @{ Segments = $segments; Inner = $inner }
}

function Get-ExecutableName([string]$Token) {
    $t = $Token.Trim().Trim('"', "'")
    $base = [System.IO.Path]::GetFileName($t.Replace('/', '\'))
    if (-not $base) { $base = $t }
    $lower = $base.ToLowerInvariant()
    foreach ($ext in @('.exe', '.cmd', '.bat', '.ps1', '.sh', '.com')) {
        if ($lower.EndsWith($ext)) { $lower = $lower.Substring(0, $lower.Length - $ext.Length); break }
    }
    return $lower
}

function Test-LooksLikeScriptPath([string]$Token) {
    return ($Token -match '[\\/]' -or $Token -match '\.(ps1|sh|cmd|bat)$')
}

function Test-CommandPolicy {
    <#
      Validates a shell command. Returns $null if allowed, else a reason.
      $Shell: 'powershell' | 'bash' | 'cmd'
    #>
    param([string]$Root, $Settings, [string]$Command, [string]$Shell, [string]$Cwd, [int]$Depth = 0)
    if ($Depth -gt 4) { return 'Command nesting too deep; cannot classify safely.' }
    if ([string]::IsNullOrWhiteSpace($Command)) { return $null }
    $cp = $Settings.command_policy
    $cwdFull = Resolve-GovPath $Cwd $Root
    if (-not (Test-InsideRoot $cwdFull $Root)) { return "Working directory '$cwdFull' is outside the project root." }

    try { $structure = Read-CommandStructure $Command $Shell } catch { return "Command rejected: $($_.Exception.Message)" }

    foreach ($in in $structure.Inner) {
        $r = Test-CommandPolicy -Root $Root -Settings $Settings -Command $in.Text -Shell $in.Shell -Cwd $Cwd -Depth ($Depth + 1)
        if ($r) { return $r }
    }

    $task = $null; $taskProblem = $null; $taskLoaded = $false
    foreach ($seg in $structure.Segments) {
        $tokens = @($seg.Tokens)

        # 1. blocked tokens anywhere (indirect invocation backstop), including values after '=' or ','
        foreach ($t in $tokens) {
            foreach ($piece in @($t) + @($t -split '[=,;]')) {
                if (-not $piece) { continue }
                $name = Get-ExecutableName $piece
                if ($cp.blocked_tokens_anywhere -contains $name) { return "Prohibited operation '$name' found in command (Git and destructive operations are prohibited)." }
            }
        }
        # strip leading bash-style environment assignments
        while ($tokens.Count -gt 0 -and $Shell -ne 'powershell' -and $tokens[0] -match '^[A-Za-z_][A-Za-z0-9_]*=') { $tokens = @($tokens | Select-Object -Skip 1) }
        # PowerShell assignment: $x = <command>  /  $x=<value>
        if ($Shell -eq 'powershell' -and $tokens.Count -gt 0 -and $tokens[0] -match '^\$') {
            if ($tokens[0] -match '^(?i)\$env:') { return 'Changing environment variables is not allowed.' }
            if ($tokens.Count -ge 2 -and $tokens[1] -match '^[-+*/]?=$') { $tokens = @($tokens | Select-Object -Skip 2) }
            elseif ($tokens[0] -match '^\$[\w:]+[-+*/]?=') { $tokens = @() }
            elseif ($tokens.Count -eq 1) { $tokens = @() }
            else { return "Dynamic invocation '$($tokens[0]) ...' cannot be classified safely." }
        }
        if ($tokens.Count -eq 0 -and $seg.Redirects.Count -eq 0) { continue }

        if ($tokens.Count -eq 0) { $exe = ''; $argv = @() } else { $exe = Get-ExecutableName $tokens[0]; $argv = @($tokens | Select-Object -Skip 1) }
        if ($exe -like '__*') { $exe = '' }   # placeholder for a sub-expression already validated as inner command

        if ($exe) {
            # 2. blocked executables
            if ($cp.blocked_executables -contains $exe) { return "Command '$exe' is prohibited by project governance." }

            # 3. scripts
            $isScript = Test-LooksLikeScriptPath $tokens[0]
            if ($isScript) {
                $full = Resolve-GovPath $tokens[0] $cwdFull
                if (-not (Test-InsideRoot $full $Root)) { return "Script '$($tokens[0])' is outside the project." }
                $rel = Get-RelPath $full $Root
                if (-not (Test-GlobMatch $rel $cp.allowed_scripts)) { return "Script '$rel' is not in command_policy.allowed_scripts (unapproved script)." }
            }
            elseif (-not ($cp.read_only_executables -contains $exe) -and -not ($cp.mutating_executables -contains $exe)) {
                return "Command '$exe' cannot be classified safely and is rejected (add it to command_policy through an owner-authorized GOV task)."
            }

            # 4. subcommands
            if ($cp.allowed_subcommands -and $cp.allowed_subcommands.Contains($exe)) {
                $sub = @($argv | Where-Object { $_ -notmatch '^-' -or $_ -in @('--version', '-v') }) | Select-Object -First 1
                if (-not $sub -or -not ($cp.allowed_subcommands[$exe] -contains $sub.ToLowerInvariant())) {
                    return "'$exe $sub' is not an allowed subcommand ($($cp.allowed_subcommands[$exe] -join ', '))."
                }
                if ($exe -eq 'docker' -and $sub -eq 'compose') {
                    $sub2 = @($argv | Select-Object -Skip 1 | Where-Object { $_ -notmatch '^-' }) | Select-Object -First 1
                    if ($sub2 -and $sub2 -notin @('up', 'down', 'build', 'ps', 'logs', 'config', 'exec', 'pull', 'start', 'stop', 'restart', 'version', 'images', 'top')) {
                        return "'docker compose $sub2' is not allowed."
                    }
                }
            }
            # 5. blocked argument patterns
            $joined = ($argv -join ' ')
            if ($cp.blocked_argument_patterns -and $cp.blocked_argument_patterns.Contains($exe)) {
                foreach ($rx in $cp.blocked_argument_patterns[$exe]) {
                    if ([regex]::IsMatch($joined, $rx)) { return "Arguments of '$exe' match a prohibited pattern ($rx)." }
                }
            }
            # 6. wrappers: inspect nested command text
            if ($cp.wrapper_executables -contains $exe) {
                $r = Test-WrapperPolicy -Root $Root -Settings $Settings -Exe $exe -WrapperArgs $argv -Cwd $cwdFull -Depth $Depth
                if ($r) { return $r }
            }
            # 7. active task required for mutating executables
            if ($cp.mutating_executables -contains $exe -or $isScript) {
                if (-not $taskLoaded) { $task = Get-ActiveTask $Root $Settings; $taskProblem = Test-ActiveTaskValid $Root $Settings $task; $taskLoaded = $true }
                $isGovTest = $isScript -and ((Get-RelPath (Resolve-GovPath $tokens[0] $cwdFull) $Root) -like '.project-governance/hooks/*')
                if ($taskProblem -and -not $isGovTest) { return "Command '$exe' changes project state and needs a valid active task: $taskProblem" }
            }
            # 8. path-creating executables: targets must be writable
            if ($cp.path_creating_executables -contains $exe) {
                foreach ($a in $argv) {
                    if ($a -match '^-') { continue }
                    $full = Resolve-GovPath $a $cwdFull
                    $r = Test-WriteAllowed -Root $Root -Settings $Settings -FullPath $full -Tool 'Command' -IsOverwrite $false
                    if ($r) { return $r }
                }
            }
        }

        # 9. path and URL arguments
        foreach ($t in $tokens) {
            $r = Test-TokenPath -Root $Root -Settings $Settings -Token $t -Cwd $cwdFull -Exe $exe
            if ($r) { return $r }
        }
        # 10. redirections
        foreach ($rd in $seg.Redirects) {
            $target = $rd.Target
            if ($cp.null_redirect_targets -contains $target.ToLowerInvariant() -or $target -match '^&\d$') { continue }
            $full = Resolve-GovPath $target $cwdFull
            if (-not (Test-InsideRoot $full $Root)) { return "Redirection target '$target' is outside the project." }
            $exists = Test-Path -LiteralPath $full
            if ($rd.Op -eq '>' -and $exists) { return "Redirection '>' would overwrite existing file '$target' (destructive overwrite prohibited)." }
            $r = Test-WriteAllowed -Root $Root -Settings $Settings -FullPath $full -Tool 'Command' -IsOverwrite $false
            if ($r) { return $r }
        }
    }
    return $null
}

function Test-TokenPath {
    param([string]$Root, $Settings, [string]$Token, [string]$Cwd, [string]$Exe)
    $values = @($Token)
    if ($Token -match '^[^=]+=(.+)$') { $values += $Matches[1] }
    foreach ($v in $values) {
        if (-not $v) { continue }
        if ($v -match '^(?i)[a-z][a-z0-9+.-]*://([^/:\s]+|\[[^\]]+\])') {
            $h = $Matches[1].ToLowerInvariant()
            if (-not ($Settings.command_policy.allowed_url_hosts -contains $h)) { return "Outbound connection to '$h' is not allowed." }
            continue
        }
        if ($v -match '(?i)\$env:|%[A-Za-z_]+%|\$HOME|\$\{HOME\}|^~') { return "Path expression '$v' cannot be verified against the project boundary." }
        if ($v -match '^-' ) { continue }
        if ($Exe -eq 'cmd' -and $v -match '^/[A-Za-z?]{1,3}$') { continue }
        $isAbs = ($v -match '^[A-Za-z]:[\\/]' -or $v -match '^\\\\' -or ($v -match '^/' -and $v -ne '/dev/null'))
        $hasParent = ($v -match '(^|[\\/])\.\.([\\/]|$)')
        if ($isAbs -or $hasParent) {
            try { $full = Resolve-GovPath $v $Cwd } catch { return "Path '$v' cannot be resolved safely." }
            if (-not (Test-InsideRoot $full $Root)) { return "Path '$v' points outside the project root." }
            if (Test-EscapingLink $full $Root) { return "Path '$v' goes through a link escaping the project." }
        }
    }
    return $null
}

function Test-WrapperPolicy {
    param([string]$Root, $Settings, [string]$Exe, [string[]]$WrapperArgs, [string]$Cwd, [int]$Depth)
    $a = @($WrapperArgs)
    switch ($Exe) {
        { $_ -in @('pwsh', 'powershell') } {
            for ($k = 0; $k -lt $a.Count; $k++) {
                $x = $a[$k].ToLowerInvariant()
                if ($x -in @('-encodedcommand', '-enc', '-e', '-ec')) { return 'Encoded PowerShell commands cannot be classified and are rejected.' }
                if ($x -in @('-command', '-c')) {
                    $text = ($a | Select-Object -Skip ($k + 1)) -join ' '
                    return (Test-CommandPolicy -Root $Root -Settings $Settings -Command $text -Shell 'powershell' -Cwd $Cwd -Depth ($Depth + 1))
                }
                if ($x -in @('-file', '-f')) {
                    if ($k + 1 -ge $a.Count) { return 'pwsh -File without script.' }
                    return (Test-ScriptAllowed $Root $Settings $a[$k + 1] $Cwd)
                }
                if ($x -notmatch '^-') { return (Test-ScriptAllowed $Root $Settings $a[$k] $Cwd) }
            }
            return 'Interactive PowerShell sessions are not allowed.'
        }
        { $_ -in @('bash', 'sh') } {
            for ($k = 0; $k -lt $a.Count; $k++) {
                if ($a[$k] -eq '-c') {
                    $text = ($a | Select-Object -Skip ($k + 1)) -join ' '
                    return (Test-CommandPolicy -Root $Root -Settings $Settings -Command $text -Shell 'bash' -Cwd $Cwd -Depth ($Depth + 1))
                }
                if ($a[$k] -notmatch '^-') { return (Test-ScriptAllowed $Root $Settings $a[$k] $Cwd) }
            }
            return 'Interactive shells are not allowed.'
        }
        'cmd' {
            for ($k = 0; $k -lt $a.Count; $k++) {
                if ($a[$k] -match '^(?i)/[ck]$') {
                    $text = ($a | Select-Object -Skip ($k + 1)) -join ' '
                    return (Test-CommandPolicy -Root $Root -Settings $Settings -Command $text -Shell 'bash' -Cwd $Cwd -Depth ($Depth + 1))
                }
            }
            return 'cmd without /c cannot be classified safely.'
        }
    }
    return $null
}

function Test-ScriptAllowed([string]$Root, $Settings, [string]$ScriptToken, [string]$Cwd) {
    $full = Resolve-GovPath $ScriptToken $Cwd
    if (-not (Test-InsideRoot $full $Root)) { return "Script '$ScriptToken' is outside the project." }
    $rel = Get-RelPath $full $Root
    if (-not (Test-GlobMatch $rel $Settings.command_policy.allowed_scripts)) { return "Script '$rel' is not an approved script." }
    return $null
}

# ---------------------------------------------------------------- completion validation

function Test-TaskCompletion([string]$Root, $Settings) {
    # Returns a list of problems (empty = OK or nothing to validate).
    $problems = [System.Collections.Generic.List[string]]::new()
    $task = Get-ActiveTask $Root $Settings
    if ($null -eq $task -or $task.status -ne 'completed') { return , $problems }

    $registry = Get-RegistryTasks $Root $Settings
    if (-not $registry.Contains($task.task_id)) { $problems.Add("Task $($task.task_id) not in TASK_REGISTRY.md.") }
    elseif ($registry[$task.task_id].status -ne 'completed') { $problems.Add("TASK_REGISTRY.md status of $($task.task_id) is '$($registry[$task.task_id].status)', expected 'completed'.") }

    $skillsDir = Join-Path $Root ($Settings.task_policy.skills_directory.Replace('/', '\'))
    if (@($task.skills).Count -lt 1) { $problems.Add('No associated skill.') }
    foreach ($s in @($task.skills)) { if (-not (Test-Path -LiteralPath (Join-Path $skillsDir "$s\SKILL.md"))) { $problems.Add("Skill '$s' missing.") } }

    foreach ($ac in @($task.acceptance_criteria)) {
        if (-not $ac.met) { $problems.Add("Acceptance criterion $($ac.id) not met.") }
        elseif ([string]::IsNullOrWhiteSpace($ac.evidence)) { $problems.Add("Acceptance criterion $($ac.id) has no evidence.") }
    }
    $tests = @($task.tests_executed)
    if ($tests.Count -eq 0) { $problems.Add('No tests_executed recorded.') }
    foreach ($t in $tests) {
        if ($t.exit_code -ne 0) { $problems.Add("Test command '$($t.command)' exit code $($t.exit_code) (must be 0).") }
        if ([string]::IsNullOrWhiteSpace($t.summary)) { $problems.Add("Test command '$($t.command)' has no result summary.") }
    }
    if (@($task.evidence).Count -eq 0) { $problems.Add('No validation evidence recorded.') }

    $logRel = $Settings.task_policy.change_log_file
    $log = Join-Path $Root ($logRel.Replace('/', '\'))
    if (Test-Path -LiteralPath $log) {
        foreach ($line in Get-Content -LiteralPath $log) {
            if (-not $line.Trim()) { continue }
            $e = $line | ConvertFrom-Json -AsHashtable
            if (-not $e.ContainsKey('task_id') -or -not $e.ContainsKey('path')) { continue }
			if ($e.task_id -ne $task.task_id -or -not $e.path) { continue }
            $rel = $e.path
            if (Test-GlobMatch $rel $Settings.task_policy.always_writable_paths) { continue }
            if ($rel -ieq $Settings.task_policy.task_registry_file) { continue }
            if (-not (Test-GlobMatch $rel @($task.allowed_paths)) -or (Test-GlobMatch $rel @($task.prohibited_paths))) {
                $problems.Add("Changed file '$rel' is outside the task scope.")
            }
        }
    }
    return , $problems
}

Export-ModuleMember -Function *
