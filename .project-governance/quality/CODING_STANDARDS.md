# Coding Standards

## 1. Principles
- **SOLID**: single responsibility per class; depend on ports (interfaces) at module/infrastructure edges; no god services.
- **Clean Code**: intention-revealing names, small functions (aim ≤ 30 lines), no comments that restate code, comments explain *why*.
- **Separation of concerns**: controllers translate HTTP; application services orchestrate; domain decides; infrastructure talks to the outside.
- **Consistent naming**: suffixes in `skills/java-springboot` and `skills/react-typescript`.
- **Small, focused classes**: split when a class has more than one reason to change (aim ≤ 300 lines).
- **No unnecessary abstractions**: no interface with a single implementation unless it is a port; no generic "BaseService".
- **No duplicated business logic**: lifecycle rules only in `TicketLifecycle`; SLA math only in the `sla` domain; scoring only in `analytics` domain. Frontend never re-implements rules beyond display (it uses API-provided states).

## 2. Java
- Java 21; records for DTOs/commands/value objects; `Optional` only as return type; no `null` returns from collections.
- Immutability by default; `final` fields; defensive copies of collections.
- Exceptions: domain/application exceptions from `shared.error`; never catch `Exception` broadly except at boundaries with logging and rethrow mapping.
- Formatting: Google Java Style via Spotless (if approved in TASK-001) or IDE default with 4-space indent, 120 columns.

## 3. TypeScript / React
- Strict mode; ESLint (typescript-eslint recommended + react-hooks) and Prettier.
- No `any`; discriminated unions for states; exhaustive `switch` with `never` check.
- Hooks start with `use`; components PascalCase; one component per file (small private helpers allowed).

## 4. SQL / Database
- Normalized schema (3NF); explicit named constraints; indexed FK and search fields; auditable changes; versioned paired migrations (see `skills/database-design`).

## 5. Frontend UX quality
- Consistent design system (tokens, common components); accessible components (WCAG 2.1 AA);
  responsive layouts; loading, error and empty states on every data view; no decorative or meaningless components.

## 6. Dependencies
Only stack dependencies and those in Accepted ADRs. Versions pinned via Spring Boot BOM / lockfile.

## 7. Prohibited in code
EasyVista connectivity; secrets; `System.out`/`console.log` left in code; commented-out code;
TODO without task ID (`// TODO(TASK-031): ...`); suppressing warnings without justification.
