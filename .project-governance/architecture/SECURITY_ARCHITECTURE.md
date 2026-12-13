# Security Architecture

Scope: a personal application, self-hosted, holding work ticket data that may contain internal
or personal information about requesters. Treat it as confidential.

## 1. Threat model (summary)

| Asset | Threat | Control |
|---|---|---|
| Account | Credential stuffing / brute force | Strong password policy, Argon2id hashing, login rate limiting and temporary lockout, audit of failures |
| Session | Hijacking, CSRF | HttpOnly + Secure + SameSite=Lax cookie, session fixation protection, CSRF token (cookie → header), idle timeout |
| Ticket data | Unauthorized read/modify | Authentication on every `/api/**` except login/health; role checks; owner-only config |
| Attachments | Malicious upload, path traversal, stored XSS | Size/type allow-list, magic-byte sniffing, generated file names, storage outside web root, `Content-Disposition: attachment`, `X-Content-Type-Options: nosniff` |
| Imports | Formula injection, zip bombs, oversized files | XLSX size and row limits (Apache POI streaming, approved in ADR-012), cell value sanitization, CSV injection escaping on export (`=`,`+`,`-`,`@` prefixed with `'`) |
| Rich text | XSS | Markdown rendered with sanitization (no raw HTML) in the SPA; CSP |
| Secrets | Leakage in repo/logs | Env vars / Docker secrets only, `.env` ignored, log masking, secret scanning hook |
| Database | SQL injection | JPA parameter binding only; native queries use bind parameters; no string-concatenated SQL |

## 2. Authentication

- Spring Security form-less JSON login (`POST /api/v1/auth/login`), server-side HTTP session.
- Owner account bootstrapped on first start from `APP_BOOTSTRAP_OWNER_USERNAME` and
  `APP_BOOTSTRAP_OWNER_PASSWORD` environment variables; forced password change on first login.
- Password storage: `DelegatingPasswordEncoder` with Argon2id default (BCrypt accepted for upgrade).
- Password policy: minimum 12 characters, checked against a small built-in common-password list.
- Lockout: 5 failed attempts → 15 min lock per username; all attempts audited.
- Logout invalidates session and clears cookies.

## 3. Authorization

| Role | Permissions |
|---|---|
| `OWNER` | Everything, including SLA policies, calendars, score weights, users, imports |
| `ANALYST` | Tickets, investigations, resolutions, knowledge, search, own analytics |
| `VIEWER` | Read-only access to tickets, knowledge, dashboards |

URL rules in `SecurityFilterChain` + `@PreAuthorize` on configuration services. Deny by default.

## 4. Transport and headers

HTTPS at the proxy; HSTS; `Content-Security-Policy: default-src 'self'; img-src 'self' data:;
connect-src 'self'; frame-ancestors 'none'`; `Referrer-Policy: same-origin`;
`X-Content-Type-Options: nosniff`; `Permissions-Policy` minimal. CORS disabled except the `local`
profile (Vite dev server origin).

## 5. Input validation

Bean Validation on every request DTO (lengths, patterns, enums, dates not in the future where
relevant). EasyVista reference pattern configurable, default `^[A-Za-z0-9._/-]{1,64}$`.
File names never used as storage paths.

## 6. Attachment handling

- Max size configurable (default 20 MB); allow-list: pdf, png, jpg, txt, log, csv, xlsx, docx, zip(off by default).
- Stored at `${app.attachments.root}/{yyyy}/{mm}/{uuid}`; resolved path must stay under root
  (`Path.normalize().startsWith(root)`), symlinks refused.
- SHA-256 checksum stored; download via authorized endpoint only.

## 7. Audit logging and data protection

- `audit_logs` append-only (see DATABASE_ARCHITECTURE.md §9); no passwords, tokens or full
  attachment contents logged.
- Logs: structured JSON in `docker` profile; requester personal data minimized in logs.
- Backups documented; database user least privilege (DML only for the app user; DDL only for
  the Flyway migration user when separated).
- Data export only on explicit user action; exports audited.

## 8. Outbound connections

None. The application contains no HTTP client to external systems. Any future outbound
connection requires an ADR. EasyVista integration is permanently out of scope (ADR-007).

## 9. Security testing

Spring Security tests for every endpoint group (401/403 matrix), CSRF tests, upload tests
(oversize, wrong type, traversal names), import injection tests, dependency vulnerability scan
(OWASP Dependency-Check Maven plugin, `npm audit`) in the quality phase. See
`quality/SECURITY_STANDARDS.md`.
