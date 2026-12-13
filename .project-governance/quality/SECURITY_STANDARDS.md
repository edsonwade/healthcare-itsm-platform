# Security Standards

Baseline: OWASP ASVS 4.0 Level 2 where applicable to a single-user self-hosted app.

## 1. Input validation
- Validate every request DTO (type, length, pattern, range, enum). Reject unknown JSON properties (`FAIL_ON_UNKNOWN_PROPERTIES=true`).
- Validate imports row by row; limit file size (default 10 MB) and rows (default 20 000).
- Never use user input in file paths, SQL strings, shell commands, or HTML without encoding.

## 2. Authentication
- Individual accounts; Argon2id hashing; minimum 12-character passwords; lockout after 5 failures for 15 minutes; generic error messages.
- Owner bootstrap only via environment variables; forced password change.

## 3. Authorization
- Deny by default; role checks on URL and method level; OWNER-only configuration (SLA, calendars, score weights, users, imports).
- Object-level checks: analysts can only modify tickets (single-tenant app, but enforce role rules consistently).

## 4. Password and secret handling
- No passwords, API keys, tokens or connection strings with credentials in source, config, tests, docs or logs.
- `.env` never committed; `.env.example` with placeholders only.
- Test credentials generated at test runtime.

## 5. Attachment handling
Allow-list extensions + MIME sniffing (magic bytes), size limit, generated storage names, storage
outside web root, path containment check, checksum, download with `Content-Disposition: attachment`
and `nosniff`. Archives disabled by default.

## 6. Web vulnerabilities
- XSS: React escaping, sanitized markdown, strict CSP, no `dangerouslySetInnerHTML`.
- CSRF: token on all state-changing requests.
- SQL injection: bind parameters only.
- Clickjacking: `frame-ancestors 'none'`.
- Formula injection: escaping on CSV/XLSX export.
- SSRF: no outbound HTTP clients exist.
- Mass assignment: explicit DTOs, never bind entities.
- Error leakage: ProblemDetail without stack traces.

## 7. Audit and data protection
Audit authentication events, configuration changes, imports, exports, archive/unarchive. Retain
audit logs; minimize personal data; document backups; HTTPS in all non-local profiles.

## 8. Dependencies
Approved dependencies only; OWASP Dependency-Check and `npm audit` in PLAN-018; no high/critical
unresolved vulnerabilities at release.

## 9. AI agent security (governance)
Secret scan on every file write (hook); blocked outbound network commands (hook); no EasyVista
URLs or clients (hook + ArchUnit rule).
