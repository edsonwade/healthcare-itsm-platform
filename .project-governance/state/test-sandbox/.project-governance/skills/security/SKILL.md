---
name: security
description: Security implementation rules for PITSCC (authentication, authorization, CSRF, password hashing, attachments, imports, secrets, headers, audit).
---

# Skill: security

## Purpose
Implement `architecture/SECURITY_ARCHITECTURE.md` and `quality/SECURITY_STANDARDS.md` in code
and configuration.

## When to use
Tasks touching authentication, authorization, attachments, imports/exports, configuration with
credentials, Docker/proxy configuration, audit, or any input handling at trust boundaries.

## Required knowledge
Spring Security 6 (filter chain, sessions, CSRF, method security), Argon2id/BCrypt, OWASP Top 10
and ASVS L2 basics, file upload risks, CSV/formula injection, HTTP security headers.

## Technical standards
- Deny by default; explicit `permitAll` only for `/api/v1/auth/login`, `/actuator/health`, static assets.
- `DelegatingPasswordEncoder` with Argon2id default.
- CSRF: `CookieCsrfTokenRepository.withHttpOnlyFalse()` + SPA header `X-XSRF-TOKEN`.
- Session: HttpOnly, Secure (non-local), SameSite=Lax, fixation protection, idle timeout.
- Secrets only from env vars / Docker secrets; `.env.example` with placeholders.
- Attachments: allow-list + magic-byte check + size limit + generated names + path containment.
- Exports: prefix `'` for cells starting with `=`, `+`, `-`, `@`, tab, CR.
- Audit every auth event and configuration change; never log secrets or full request bodies.

## Project conventions
Roles `OWNER`, `ANALYST`, `VIEWER`; `@PreAuthorize("hasRole('OWNER')")` on configuration services;
security tests in `*SecurityIT`.

## Allowed operations
Security configuration and code in allowed paths; adding approved dependencies (spring-boot-starter-security,
Argon2 via Bouncy Castle as required by Spring Security — ADR required if not yet accepted).

## Prohibited operations
Hardcoded passwords/keys/tokens (including in tests: use generated values), disabling CSRF globally,
`permitAll` on business endpoints, CORS `*`, logging credentials, storing tokens in browser storage,
outbound connections, EasyVista credentials of any kind.

## Implementation guidelines
1. Write the 401/403 matrix test for new endpoints first.
2. Implement rules; verify CSRF on mutating endpoints.
3. For uploads/imports, add hostile-input tests (traversal names, wrong magic bytes, huge files, formula cells).
4. Run the secret scan (pre-execution hook does it on every write) and the test suite.

## Testing requirements
Spring Security tests, CSRF tests, lockout tests, upload/import hostile tests, dependency scans in PLAN-018.

## Validation checklist
- [ ] Endpoint security matrix tested
- [ ] No secrets in code/config/tests
- [ ] Input validated at boundary
- [ ] Audit entries for security-relevant actions
- [ ] Evidence recorded

## Related plans
PLAN-001, 004, 005, 007, 008, 017, 018, 019.

## Related tasks
TASK-001, 003, 011–013, 016, 021, 022, 024, 045, 046, 048, 049.
