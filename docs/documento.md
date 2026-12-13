# PROJECT: PERSONAL IT SUPPORT COMMAND CENTER

## 1. Project Vision

Build a premium, enterprise-grade Personal IT Support Management System for an IT professional who works with EasyVista.

EasyVista remains the company's official ITSM platform.

This application is an independent personal workspace designed to organize, track, investigate, document, measure and analyze tickets handled by the user.

The user continues receiving, investigating, resolving and officially closing tickets directly in EasyVista.

**There is NO integration with EasyVista.**

All ticket information and status changes must be registered manually or imported through authorized CSV/Excel files.

The application must provide:
- Complete ticket management.
- Real-time operational tracking.
- SLA monitoring.
- Personal performance analytics.
- Resolution time measurement.
- Historical traceability.
- Technical knowledge management.

## 2. Technology Stack

### Backend
- Java 21+
- Spring Boot 3+
- Spring Security
- Spring Data JPA
- Hibernate
- Maven
- REST API
- Bean Validation
- Springdoc OpenAPI
- WebSocket / Server-Sent Events for real-time updates.

### Frontend
- React
- TypeScript
- Tailwind CSS
- shadcn/ui
- TanStack Table
- Recharts
- React Query

### Database
- PostgreSQL as the primary recommended database.
- Oracle compatibility through a database abstraction layer.
- Flyway for database migrations.

### Architecture
- Clean Architecture principles.
- Modular monolith.
- DTO-based REST API.
- Service and repository layers.
- Centralized exception handling.
- Automated tests.

## 3. Core Modules

### 3.1 Dashboard

Create an interactive operational dashboard containing:

- Total registered tickets.
- Tickets being investigated.
- Tickets resolved.
- Tickets reopened.
- Tickets pending action.
- Tickets approaching SLA deadlines.
- Tickets with breached SLAs.
- Average resolution time.
- SLA compliance percentage.
- Monthly ticket activity.
- Personal performance score.
- Resolution performance trends.
- Most common problems.
- Most frequent solutions.

Provide date filters and priority filters.

### 3.2 Personal Ticket Management

Allow manual registration of EasyVista tickets.

Fields:
- Internal ID.
- EasyVista ticket reference.
- Subject.
- Description.
- Category.
- Subcategory.
- Priority (P1, P2, P3, P4, P5).
- Requester.
- Analyst responsible.
- Date received.
- Current personal status.
- SLA target.
- Personal comments.
- Investigation notes.
- Resolution summary.
- Tags.
- Attachments.

Support complete CRUD operations.

### 3.3 Priority Management

Implement five ticket priorities:

| Priority | Level | Importance |
|---|---|---|
| P1 | Critical | Highest urgency |
| P2 | High | Very high urgency |
| P3 | Medium | Normal urgency |
| P4 | Low | Low urgency |
| P5 | Very Low | Lowest urgency |

Use distinct visual indicators for each priority.

Allow configurable SLA targets for every priority.

Do not hardcode assumed company SLA durations.

Allow administrators or the application owner to configure:
- Target response time.
- Target resolution time.
- Business hours.
- Working days.
- Holidays.
- SLA calendar.
- Escalation thresholds.

### 3.4 Ticket Lifecycle

Implement:
- New
- To Do
- In Progress
- Waiting
- Resolved
- Reopened
- Archived

These statuses belong exclusively to the personal application.

The user manually updates the status after performing the corresponding action in EasyVista.

Maintain complete status history, including:
- Previous status.
- New status.
- Change date.
- Comments.
- Reason for change.

### 3.5 Investigation Management

Each ticket must support multiple investigation records.

Store:
- Investigation date.
- Symptoms.
- Technical analysis.
- Tests performed.
- Findings.
- Root cause.
- Comments.
- Outcome.
- Time spent investigating.

Allow multiple investigation sessions for the same ticket.

### 3.6 Resolution History

Never overwrite previous resolutions.

Implement resolution cycles.

Every time a ticket is resolved, create a new resolution record.

If the ticket is reopened in EasyVista, the user must manually mark it as Reopened in the personal application.

Preserve all previous resolution records and start a new investigation cycle.

Record:
- Resolution start.
- Resolution completion.
- Total resolution duration.
- SLA compliance.
- Resolution outcome.

### 3.7 Reopened Tickets

Create a dedicated page showing all tickets manually marked as reopened.

Display:
- EasyVista reference.
- Original problem.
- Previous resolution.
- Previous investigation.
- Reopening reason.
- Reopening date.
- Current investigation.
- Latest personal status.
- Number of reopening cycles.
- Previous SLA performance.

### 3.8 Real-Time Kanban Board

Create a professional, interactive Kanban board for managing tickets.

Kanban columns:

1. New
2. To Do
3. In Progress
4. Waiting
5. Resolved
6. Reopened

Each ticket card must display:

- EasyVista reference.
- Ticket title.
- Priority.
- Assigned analyst.
- Creation date.
- Time elapsed.
- SLA countdown.
- SLA status.
- Current stage.

Requirements:

- Drag-and-drop ticket movement.
- Real-time updates.
- Instant status changes.
- Priority color indicators.
- SLA countdown on each card.
- Visual warnings when deadlines approach.
- Red indicators for breached SLAs.
- Filters by priority, status and analyst.
- Sorting by urgency and SLA deadline.
- Search directly from the Kanban board.

The Kanban board must be the main operational interface for tracking daily work.

### 3.9 Real-Time SLA Tracking

Implement an SLA management engine.

Every ticket must have an independently tracked SLA based on its priority.

Track:

- Ticket creation timestamp.
- First response timestamp.
- Investigation start.
- Resolution timestamp.
- Total elapsed time.
- Active working time.
- Time spent waiting.
- Remaining SLA time.
- SLA breach timestamp.

Display a live countdown.

SLA timers must update without requiring a page refresh.

Support two timing modes:

**Calendar time**
- Counts all elapsed time.

**Business time**
- Counts only configured working hours and working days.
- Excludes configured holidays and non-working periods.

Waiting time must be tracked separately.

Allow configurable rules to determine whether waiting time pauses the SLA clock.

Display SLA states:

- Within SLA.
- Approaching deadline.
- Critical deadline.
- SLA breached.
- Resolved within SLA.
- Resolved outside SLA.

Use configurable warning thresholds.

Example:

| Priority | Target resolution time |
|---|---|
| P1 | Configurable |
| P2 | Configurable |
| P3 | Configurable |
| P4 | Configurable |
| P5 | Configurable |

Do not assume these values are company-defined until manually configured.

### 3.10 Time Tracking

Implement detailed time tracking per ticket.

Measure:

- Total ticket lifetime.
- Active investigation time.
- Waiting time.
- Actual resolution time.
- Time between investigation sessions.
- Time spent in each Kanban stage.

Allow starting, pausing and stopping investigation sessions.

Store timestamps for every session.

The system must distinguish between elapsed resolution time and actual working time.

### 3.11 Personal Performance Analytics

Create a dedicated Performance & Productivity module.

Measure the performance of the analyst responsible for each ticket.

Include:

**Resolution Performance**
- Total tickets resolved.
- Average resolution time.
- Median resolution time.
- Fastest resolution.
- Tickets resolved within SLA.
- Tickets resolved outside SLA.

**SLA Performance**
- SLA compliance percentage.
- Number of SLA breaches.
- Number of tickets approaching deadlines.
- Average SLA consumption.
- SLA compliance by priority.

**Quality Performance**
- Reopened ticket percentage.
- Number of reopened tickets.
- Repeated incidents.
- Resolution effectiveness.
- First-time resolution rate.

**Workload Performance**
- Tickets currently assigned.
- Tickets under investigation.
- Tickets waiting.
- Tickets resolved per week.
- Tickets resolved per month.

Allow filtering by:
- Date range.
- Priority.
- Analyst.
- Category.
- Resolution status.

### 3.12 Performance Score and Trend Charts

Implement an explainable performance scoring system.

The performance score must consider:

- SLA compliance.
- Resolution time.
- Ticket priority.
- Reopened tickets.
- Resolution effectiveness.
- Workload.

Display:

- Overall performance score.
- Monthly performance.
- Weekly performance.
- SLA compliance trend.
- Resolution time trend.
- Reopening trend.

**Important performance rule:**

When a ticket exceeds its configured SLA, the corresponding SLA performance indicator must decrease.

When several tickets breach their deadlines, the overall SLA performance trend must reflect this deterioration.

Use a downward trend in the performance chart when performance deteriorates.

When tickets are consistently resolved within SLA, show improvement.

Do not calculate performance using arbitrary values. Make scoring weights configurable and document the calculation.

Distinguish between:
- SLA compliance.
- Individual productivity.
- Resolution quality.

A ticket should not automatically be considered poor performance simply because it has a difficult technical root cause.

### 3.13 Personal Knowledge Base

Allow converting resolved tickets into knowledge articles.

Each article contains:
- Problem.
- Symptoms.
- Root cause.
- Technical environment.
- Troubleshooting steps.
- Final solution.
- Related tickets.
- Tags.
- Category.

Implement full-text search.

Allow creating knowledge articles independently of tickets.

### 3.14 Advanced Search

Search across:
- EasyVista reference.
- Ticket title.
- Description.
- Error messages.
- Investigation notes.
- Root cause.
- Previous solutions.
- Knowledge articles.

Support filters, sorting, pagination and multi-keyword search.

### 3.15 Similar Historical Tickets

When registering a new ticket, identify similar historical problems.

Display previous cases with:
- Original problem.
- Root cause.
- Resolution.
- Related knowledge articles.
- Previous resolution duration.
- Previous SLA outcome.

Keep recommendations informational. Never automatically apply an old solution.

## 4. Database Model

Create normalized relational tables:

- tickets
- ticket_categories
- ticket_tags
- tags
- ticket_status_history
- ticket_comments
- ticket_investigations
- ticket_investigation_sessions
- ticket_resolution_cycles
- ticket_resolutions
- ticket_priorities
- sla_policies
- sla_calendars
- sla_tracking
- ticket_time_entries
- analysts
- performance_metrics
- performance_snapshots
- knowledge_articles
- knowledge_article_tags
- ticket_attachments
- favorites
- audit_logs

Use UUID primary keys, foreign keys, appropriate indexes and database constraints.

Use Flyway for database migrations.

Store timestamps consistently and support the user's configured timezone.

Calculate SLA deadlines using the applicable SLA calendar and priority policy.

## 5. EasyVista Independence

The application must not depend on EasyVista availability or connectivity.

There must be no:
- EasyVista API integration.
- Automatic ticket synchronization.
- Automatic status synchronization.
- Webhooks.
- Direct database access to EasyVista.
- Automated ticket closure.

Support:
- Manual ticket creation.
- Copy/paste ticket information.
- CSV import.
- Excel import.
- Export to CSV/Excel.
- Manual status updates.
- Manual reopening registration.
- Manual resolution documentation.

The user always performs official ticket operations directly in EasyVista.

## 6. Security

Implement:
- Individual authentication.
- Secure password storage.
- Role-based authorization where appropriate.
- Input validation.
- Secure attachment handling.
- Audit logging.
- Data protection.

## 7. Development Requirements

Build a fully functional application, not just a UI prototype.

Deliver:
- Complete backend.
- Complete frontend.
- SQL migrations.
- API documentation.
- Unit tests.
- Integration tests.
- Docker configuration.
- Installation instructions.
- Sample demonstration data.

Implement automated tests for:
- SLA calculations.
- Priority-based deadlines.
- Business calendars.
- Waiting-time rules.
- Reopened ticket cycles.
- Resolution duration.
- Performance scoring.
- Performance trend calculations.

Prioritize clean architecture, maintainability, usability and excellent information organization.

## 8. Final Objective

The application must allow the user to know immediately:

1. Which tickets am I currently investigating?
2. Which tickets have I already resolved?
3. Which tickets have been reopened?
4. How much time do I have left before an SLA breach?
5. Which tickets have exceeded their SLA?
6. How long did each ticket take to resolve?
7. What is my SLA compliance percentage?
8. How is my performance evolving?
9. Have I encountered this problem before?
10. What was the previous root cause?
11. What solution worked previously?

EasyVista remains the official ticket management system.

This application is the user's independent personal technical workspace, operational ticket tracker, SLA monitoring platform, performance analytics system and knowledge repository.

## 9. Architectural Decision

- Backend: Java 21+ with Spring Boot 3+.
- Frontend: React + TypeScript.
- Primary database: PostgreSQL.
- Alternative database: Oracle.
- Database migrations: Flyway.
- Architecture: Modular Monolith.
- Integration with EasyVista: None.
- Ticket registration and status management: Manual.
- Import/export: CSV and Excel.
- Real-time tracking: WebSocket or Server-Sent Events.
- SLA engine: Priority-based configurable policies.
- Analytics: Historical performance and SLA compliance.

Build a complete, professional-grade product with particular emphasis on usability, operational visibility, historical traceability, SLA compliance, performance measurement and technical knowledge retrieval.