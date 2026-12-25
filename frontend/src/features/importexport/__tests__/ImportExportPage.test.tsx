import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import {
  IMPORT_ID,
  importJobFixture,
  importJobHandler,
  importRowFixture,
  importRowsHandler,
} from '@/test/msw/importHandlers';
import { api, server } from '@/test/msw/server';
import { problem, TICKET_ID } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';
import type { ImportJob } from '../types';

const REVIEW = `/import?job=${IMPORT_ID}`;

/** Value of the count `label`. */
const count = (label: string) =>
  screen.getByText(label, { selector: 'dt' }).parentElement?.querySelector('dd')?.textContent;

const listFile = (name = 'lista.csv') => new File(['Assunto;Prioridade\nVPN;3'], name);

describe('ImportExportPage', () => {
  beforeAll(async () => {
    await import('../pages/ImportExportPage');
  });

  afterEach(() => {
    vi.restoreAllMocks();
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  describe('choosing a file', () => {
    it('uploads the file and shows its preview, kept in the URL', async () => {
      const user = userEvent.setup();
      const contentTypes: (string | null)[] = [];
      server.use(
        rest.post(api('/imports/preview'), ({ request }) => {
          contentTypes.push(request.headers.get('Content-Type'));
          return HttpResponse.json(importJobFixture(), { status: 201 });
        }),
        importJobHandler(() => importJobFixture()),
        importRowsHandler([importRowFixture()]),
      );
      const { router } = renderApp('/import');
      expect(await screen.findByLabelText(/Time zone of the dates/)).toHaveValue('Europe/Lisbon');
      await user.upload(screen.getByLabelText(/^File/), listFile());
      await user.click(screen.getByRole('button', { name: 'Preview' }));

      expect(await screen.findByText('lista.csv')).toBeInTheDocument();
      expect(currentUrl(router)).toBe(REVIEW);
      // Not JSON: the browser writes the multipart boundary.
      expect(contentTypes).toHaveLength(1);
      expect(contentTypes[0]).not.toContain('json');
    });

    it('refuses a missing or unsupported file without sending it', async () => {
      const user = userEvent.setup({ applyAccept: false });
      renderApp('/import');
      await user.click(await screen.findByRole('button', { name: 'Preview' }));
      expect(screen.getByText('Choose a file.')).toBeInTheDocument();
      await user.upload(screen.getByLabelText(/^File/), listFile('lista.pdf'));
      await user.click(screen.getByRole('button', { name: 'Preview' }));
      expect(screen.getByText('Choose a CSV, Excel (.xlsx) or JSON file.')).toBeInTheDocument();
    });

    it('shows why the server refused the file', async () => {
      const user = userEvent.setup();
      server.use(
        rest.post(api('/imports/preview'), () => problem(422, "Missing columns: 'Assunto'.")),
      );
      renderApp('/import');
      await user.upload(await screen.findByLabelText(/^File/), listFile());
      await user.click(screen.getByRole('button', { name: 'Preview' }));
      expect(await screen.findByRole('alert')).toHaveTextContent("Missing columns: 'Assunto'.");
    });
  });

  describe('reviewing', () => {
    it('counts what the file would do and starts with the rows in error', async () => {
      const user = userEvent.setup();
      const seen: string[] = [];
      server.use(
        importJobHandler(() => importJobFixture()),
        importRowsHandler(
          [
            importRowFixture({
              line: 4,
              status: 'INVALID',
              kind: null,
              messages: ['The subject is required.', 'The creation date is required.'],
            }),
          ],
          seen,
          120,
        ),
      );
      renderApp(REVIEW);
      const table = await screen.findByRole('table', { name: 'Rows' });
      expect(within(table).getByText('The subject is required.')).toBeInTheDocument();
      expect(within(table).getByText('The creation date is required.')).toBeInTheDocument();
      expect(seen).toEqual(['?status=INVALID&page=0&size=50']);
      expect(['Rows', 'New', 'Reopened', 'Changed', 'Unchanged', 'Errors'].map(count)).toEqual([
        '7',
        '3',
        '1',
        '1',
        '1',
        '1',
      ]);

      await user.click(screen.getByRole('button', { name: 'Next' }));
      await waitFor(() => expect(seen.at(-1)).toBe('?status=INVALID&page=1&size=50'));
      await user.selectOptions(screen.getByLabelText('Show'), 'Reopened');
      await waitFor(() => expect(seen.at(-1)).toBe('?kind=REOPENED&page=0&size=50'));
    });

    it('asks what unknown statuses mean and shows the new counts', async () => {
      const user = userEvent.setup();
      let job = importJobFixture({ unknownStatuses: ['Resolvido', 'Suspenso'], errorRows: 2 });
      const bodies: unknown[] = [];
      server.use(
        importJobHandler(() => job),
        importRowsHandler([]),
        rest.post(api(`/imports/${IMPORT_ID}/status-mappings`), async ({ request }) => {
          bodies.push(await request.json());
          job = importJobFixture({ unknownStatuses: [], errorRows: 0, newTickets: 5 });
          return HttpResponse.json(job);
        }),
      );
      renderApp(REVIEW);
      const apply = await screen.findByRole('button', { name: 'Apply and check again' });
      expect(apply).toBeDisabled();
      const select = screen.getByLabelText('Resolvido');
      expect(within(select).queryByRole('option', { name: 'Archived' })).toBeNull();
      await user.selectOptions(select, 'Resolved');
      await user.click(apply);

      await waitFor(() => expect(count('New')).toBe('5'));
      expect(bodies).toEqual([{ mappings: [{ fileStatus: 'Resolvido', status: 'RESOLVED' }] }]);
      expect(screen.queryByRole('button', { name: 'Apply and check again' })).toBeNull();
    });

    it('makes the owner choose what happens to existing tickets, then shows the result', async () => {
      const user = userEvent.setup();
      let job = importJobFixture();
      const bodies: unknown[] = [];
      server.use(
        importJobHandler(() => job),
        importRowsHandler([
          importRowFixture({ status: 'IMPORTED', ticketId: TICKET_ID, changedFields: ['subject'] }),
        ]),
        rest.post(api(`/imports/${IMPORT_ID}/confirm`), async ({ request }) => {
          bodies.push(await request.json());
          job = importJobFixture({ status: 'COMPLETED', importedRows: 5, skippedRows: 1 });
          return HttpResponse.json(job);
        }),
      );
      renderApp(REVIEW);
      expect(await screen.findByRole('button', { name: 'Import' })).toBeDisabled();
      await user.click(screen.getByRole('radio', { name: /Leave them as they are/ }));
      expect(screen.getByRole('button', { name: 'Import 3 tickets' })).toBeEnabled();
      await user.click(screen.getByRole('radio', { name: /Update them/ }));
      await user.click(screen.getByRole('button', { name: 'Import 5 tickets' }));

      expect(await screen.findByText('The import has finished.')).toBeInTheDocument();
      expect(bodies).toEqual([{ duplicateStrategy: 'UPDATE' }]);
      expect(count('Imported')).toBe('5');
      expect(await screen.findByRole('link', { name: 'I-1' })).toHaveAttribute(
        'href',
        `/tickets/${TICKET_ID}`,
      );
      expect(screen.getByText('Changes: subject.')).toBeInTheDocument();
    });

    it('does not ask about existing tickets when none would change', async () => {
      server.use(
        importJobHandler(() =>
          importJobFixture({ newTickets: 0, reopenedTickets: 0, changedTickets: 0 }),
        ),
        importRowsHandler([]),
      );
      renderApp(REVIEW);
      expect(await screen.findByRole('button', { name: 'Nothing to import' })).toBeDisabled();
      expect(screen.queryByRole('radio')).toBeNull();
    });

    it('shows why a confirmation was refused', async () => {
      const user = userEvent.setup();
      server.use(
        importJobHandler(() => importJobFixture({ reopenedTickets: 0, changedTickets: 0 })),
        importRowsHandler([]),
        rest.post(api(`/imports/${IMPORT_ID}/confirm`), () => problem(422, 'No row is valid.')),
      );
      renderApp(REVIEW);
      await user.click(await screen.findByRole('button', { name: 'Import 3 tickets' }));
      expect(await screen.findByRole('alert')).toHaveTextContent('No row is valid.');
    });
  });

  it('follows a long import to its end after the proxy gave up on the request', async () => {
    const user = userEvent.setup();
    const running = (importedRows: number): ImportJob =>
      importJobFixture({ status: 'IMPORTING', validRows: 1500, importedRows });
    let job = importJobFixture({ reopenedTickets: 0, changedTickets: 0 });
    server.use(
      importJobHandler(() => job),
      importRowsHandler([]),
      rest.post(api(`/imports/${IMPORT_ID}/confirm`), () => {
        job = running(500);
        return new HttpResponse('<html>Gateway Time-out</html>', { status: 504 });
      }),
    );
    renderApp(REVIEW);
    await user.click(await screen.findByRole('button', { name: 'Import 3 tickets' }));

    expect(await screen.findByText(/500 of 1,500 rows/)).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'Rows imported' })).toHaveValue(500);
    expect(screen.queryByRole('alert')).toBeNull();
    job = importJobFixture({ status: 'COMPLETED', importedRows: 1500 });
    expect(await screen.findByText('The import has finished.')).toBeInTheDocument();
    expect(count('Imported')).toBe('1,500');
  });

  it('says so when an import does not exist, and lets the owner start again', async () => {
    const user = userEvent.setup();
    server.use(rest.get(api('/imports/:id'), () => problem(404, 'Import not found.')));
    const { router } = renderApp(REVIEW);
    expect(await screen.findByText('Import not found.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Choose another file' }));
    expect(await screen.findByRole('form', { name: 'Choose a file' })).toBeInTheDocument();
    expect(currentUrl(router)).toBe('/import');
  });

  describe('exporting', () => {
    const createObjectURL = vi.fn(() => 'blob:test');
    let saved: string[] = [];

    beforeEach(() => {
      saved = [];
      createObjectURL.mockClear();
      // jsdom has neither object URLs nor downloads.
      Object.assign(URL, { createObjectURL, revokeObjectURL: () => undefined });
      vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function click(
        this: HTMLAnchorElement,
      ) {
        saved.push(this.download);
      });
    });

    it('downloads the file with the chosen filters', async () => {
      const user = userEvent.setup();
      const seen: string[] = [];
      server.use(
        rest.get(api('/exports/tickets'), ({ request }) => {
          seen.push(new URL(request.url).search);
          return new HttpResponse('content', {
            headers: {
              'Content-Type': 'text/csv',
              'Content-Disposition': 'attachment; filename="tickets-2026-12-15.csv"',
            },
          });
        }),
      );
      renderApp('/import');
      await user.click(await screen.findByRole('button', { name: 'Export tickets' }));
      const dialog = screen.getByRole('dialog', { name: 'Export tickets' });
      expect(within(dialog).getByRole('radio', { name: 'Excel (.xlsx)' })).toBeChecked();
      await user.click(within(dialog).getByRole('radio', { name: 'CSV' }));
      await user.click(within(dialog).getByRole('checkbox', { name: 'Resolved' }));
      await user.click(within(dialog).getByRole('checkbox', { name: 'New' }));
      await user.click(within(dialog).getByRole('checkbox', { name: 'P1 Critical' }));
      await user.click(within(dialog).getByRole('button', { name: 'Export' }));

      expect(await screen.findByText('tickets-2026-12-15.csv was exported.')).toBeInTheDocument();
      expect(screen.queryByRole('dialog')).toBeNull();
      expect(seen).toEqual([
        '?format=csv&timeZone=Europe%2FLisbon&status=NEW&status=RESOLVED&priority=P1',
      ]);
      expect(saved).toEqual(['tickets-2026-12-15.csv']);
      expect(createObjectURL).toHaveBeenCalledOnce();
    });

    it('keeps the dialog open and says why an export failed', async () => {
      const user = userEvent.setup();
      server.use(
        rest.get(api('/exports/tickets'), () => problem(422, 'More than the limit of 20000.')),
      );
      renderApp('/import');
      await user.click(await screen.findByRole('button', { name: 'Export tickets' }));
      await user.click(screen.getByRole('button', { name: 'Export' }));
      expect(await screen.findByRole('alert')).toHaveTextContent('More than the limit of 20000.');
      expect(saved).toEqual([]);
      await user.click(screen.getByRole('button', { name: 'Cancel' }));
      expect(screen.queryByRole('dialog')).toBeNull();
    });
  });

  it.each(['ANALYST', 'VIEWER'] as const)('offers nothing to the role %s', async (role) => {
    server.use(...signedInHandlers({ ...testUser, role }));
    renderApp(REVIEW);
    expect(await screen.findByText('Only for the owner')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Export tickets' })).toBeNull();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    const user = userEvent.setup();
    document.documentElement.dataset.theme = theme;
    server.use(
      importJobHandler(() => importJobFixture({ unknownStatuses: ['Resolvido'] })),
      importRowsHandler([importRowFixture()]),
    );
    const { container } = renderApp(REVIEW);
    await screen.findByRole('table', { name: 'Rows' });
    await user.click(screen.getByRole('button', { name: 'Export tickets' }));
    expect(await axeViolations(container)).toEqual([]);
  });
});
