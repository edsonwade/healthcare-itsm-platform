# Test commands (run by the owner)

PowerShell, from the project root. Docker must be running. After any change in an area,
run that area's commands again.

## Backend (unit + PostgreSQL + Oracle integration tests, coverage gates)

```powershell
.\backend\mvnw.cmd -f backend\pom.xml -B -U verify -Poracle-it
```

Coverage report: `backend\target\site\jacoco\index.html`

## Frontend (run in this order)

```powershell
npm --prefix frontend ci
```

```powershell
npm --prefix frontend audit
```

```powershell
npm --prefix frontend run format:check
```

```powershell
npm --prefix frontend run lint
```

```powershell
npm --prefix frontend run typecheck
```

```powershell
npm --prefix frontend run test
```

```powershell
npm --prefix frontend run build
```

## End-to-end (Firefox, builds its own Docker Compose stack)

```powershell
node frontend/node_modules/@playwright/test/cli.js test -c tests/playwright.config.ts
```

## Governance checks (only after changing hooks, configuration or `.claude`)

```powershell
pwsh -NoProfile -File .project-governance\hooks\tests\Test-Hooks.ps1
```

```powershell
pwsh -NoProfile -File .project-governance\hooks\tests\Invoke-GovernanceValidation.ps1
```
