# User Guide

How to use the Personal IT Support Command Center (PITSCC) day to day.

## What this application does

PITSCC is a personal workspace for an IT support analyst who works with EasyVista. EasyVista remains the official ITSM system. This application is an independent tool for organizing, tracking and analyzing tickets.

There is no integration with EasyVista. All ticket information is registered manually or imported through CSV/Excel files.

## The 11 questions this application answers

| # | Question | Where to find the answer |
|---|---|---|
| 1 | Which tickets am I currently investigating? | Dashboard, Kanban board (IN_PROGRESS column) |
| 2 | Which tickets have I already resolved? | Dashboard (resolved count), Kanban (RESOLVED column) |
| 3 | Which tickets have been reopened? | Reopened tickets page, Dashboard (reopened count) |
| 4 | How much time do I have left before an SLA breach? | Live SLA countdown on every Kanban card and ticket detail |
| 5 | Which tickets have exceeded their SLA? | Dashboard (breached SLA count), SLA states filter |
| 6 | How long did each ticket take to resolve? | Ticket detail (resolution time), time tracking |
| 7 | What is my SLA compliance percentage? | Dashboard (SLA compliance %), Performance analytics |
| 8 | How is my performance evolving? | Performance analytics (trends, weekly/monthly) |
| 9 | Have I encountered this problem before? | Advanced search, similar tickets suggestions |
| 10 | What was the previous root cause? | Similar tickets (shows root cause from past cases) |
| 11 | What solution worked previously? | Similar tickets (shows resolution), knowledge base articles |

## Dashboard

The dashboard is the landing page. It shows:

- Total registered tickets
- Tickets being investigated, resolved, reopened, pending
- Tickets approaching SLA deadlines
- Tickets with breached SLAs
- Average resolution time
- SLA compliance percentage
- Monthly ticket activity chart
- Performance score with trend
- Most common problems and solutions

Use the date and priority filters at the top to narrow the view.

## Ticket management

### Registering a ticket

A quick registration needs four fields: EasyVista reference, subject, priority and category. All other fields are optional and can be filled in later.

Fields available:
- EasyVista ticket reference
- Subject and description
- Category and subcategory
- Priority (P1 Critical through P5 Very Low)
- Requester
- Tags
- Attachments

### Ticket statuses

Statuses belong to this application only and are independent of EasyVista.

```
NEW -> TO_DO -> IN_PROGRESS <-> WAITING
                    |
                    v
                RESOLVED -> REOPENED -> IN_PROGRESS / WAITING / RESOLVED
                    |
                    v
                ARCHIVED
```

Every transition records the previous status, timestamp, reason and comment.

### Resolving a ticket

When you resolve a ticket, a resolution record is created. The record is immutable: it stores the resolution details, duration and SLA outcome permanently.

### Reopening a ticket

Reopening keeps every earlier resolution and starts a new resolution cycle with its own SLA clock. The reopened tickets page shows the previous resolution, reopening reason, cycle count and previous SLA performance. Tickets reopened more than once are highlighted.

## Kanban board

The Kanban board shows tickets as cards in columns: New, To Do, In Progress, Waiting, Resolved, Reopened.

- Drag and drop cards between columns to change status
- Each card shows a live SLA countdown
- Filter by priority, search within the board, sort by urgency

## SLA engine

### How SLA works

SLA policies are configured per priority level. Each policy sets response and resolution targets.

| Feature | Behavior |
|---|---|
| Timing modes | **Calendar**: counts all elapsed time. **Business**: counts only working hours and days, excluding holidays |
| Waiting time | Always recorded. A configurable rule decides whether it pauses the SLA clock |
| States | Within SLA, Approaching, Critical, Breached, Resolved within SLA, Resolved outside SLA |
| Live countdown | Updates without page refresh via Server-Sent Events |

If no policy is configured for a priority, tickets show "Not configured" instead of a countdown.

### Configuring SLA policies

Set response and resolution targets per priority. Configure working hours, working days and holidays in the business calendar. Changes create new policy versions; past results are never recalculated.

## Time tracking

The application tracks:
- Ticket lifetime (total elapsed time)
- Active investigation time
- Waiting time
- Time in each stage

Start, pause and stop investigation sessions from the ticket detail page.

## Investigations

Each ticket can have multiple investigation records. An investigation captures:
- Symptoms observed
- Analysis performed
- Tests run
- Findings
- Root cause
- Outcome
- Time spent

## Performance analytics

The Performance page shows:

- **Resolution metrics**: total resolved, average/median/fastest resolution time, resolved within and outside SLA
- **SLA metrics**: compliance % overall and by priority, breaches, approaching deadlines, average SLA consumption
- **Quality metrics**: reopen rate, repeated incidents, first-time resolution rate
- **Workload metrics**: assigned, investigating, waiting, resolved per week and month
- **Explainable score**: a weighted, configurable combination of SLA compliance, resolution time, quality, effectiveness and workload, with its breakdown and trend

## Knowledge base

Turn a resolved ticket into a knowledge article, or write a standalone article. Articles are searchable with full-text search.

## Advanced search

Search across ticket references, descriptions, error messages, investigation notes, root causes, solutions and knowledge articles using multiple keywords.

## Similar tickets

When registering a new ticket, the application shows past cases with matching characteristics. Each suggestion shows the root cause, resolution, duration and SLA outcome. Suggestions are for reference only and are never applied automatically.

## Error photo analysis

When an error screenshot is attached to a ticket (PNG or JPEG), you can analyze it directly in the application.

### Viewing photos

1. Open a ticket's **Attachments** tab
2. Click on an image attachment name to open the **Photo Viewer**
3. Use the zoom controls (0.5x to 4x) to inspect the error

### Recording the context

For each photo, record:
- **Affected application**: which application shows the error
- **Screen**: which screen or page the error appeared on

### Reading text from a photo (OCR)

1. Click **Read text** to extract text from the screenshot using local OCR
2. The extracted text appears as a proposal in an editable text area
3. Review and correct the text if needed
4. Click **Confirm** to save the metadata

The text extraction runs entirely on your machine using Tesseract. Photos never leave the machine and no external service is called.

### Requirements for OCR

The OCR engine (Tesseract) must be installed on the machine running the backend. Configure the data path in the application:

| Variable | Purpose | Default |
|---|---|---|
| `app.ocr.data-path` | Path to the Tesseract `tessdata` directory | (system default) |
| `app.ocr.language` | OCR languages | `eng+por` |

If Tesseract is not installed, photo viewing and metadata recording still work; only the text extraction button is unavailable.

## Import and export

### Import

Import tickets from CSV or Excel files. The import flow:

1. Upload the file
2. Preview the data with row-level validation
3. Fix any issues
4. Confirm the import

### Export

Export tickets to CSV or Excel. Apply filters before exporting to narrow the data set.

## Workflow

A typical daily workflow:

1. Open the **Dashboard** for an overview of your ticket status
2. Check the **Kanban board** for SLA countdowns and priorities
3. Register new tickets as you receive them in EasyVista
4. Move tickets through statuses as you work on them
5. Record investigation notes and findings
6. Resolve tickets and document the solution
7. Check **Performance analytics** to track your trends
8. Build the **Knowledge base** with solutions for recurring problems
9. Use **Advanced search** when you encounter a familiar problem
