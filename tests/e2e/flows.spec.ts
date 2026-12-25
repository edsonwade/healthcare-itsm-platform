// The owner's working day against the real stack: each flow builds on the ticket of the one before.
// One page for all of them: the refresh token rotates, so a session cannot be copied between tabs.
import { expect, test, type Page } from '../../frontend/node_modules/@playwright/test';

const FIRST = { reference: 'E2E-1001', subject: 'Printer queue stuck on the radiology floor' };
const SECOND = { reference: 'E2E-1002', subject: 'Printer queue stuck in radiology again' };
const IMPORTED = { reference: 'E2E-2001', subject: 'Scanner does not reach the shared folder' };

test.describe.configure({ mode: 'serial' });

let page: Page;

test.beforeAll(async ({ browser }) => {
  page = await browser.newPage();
});

test.afterEach(async () => {
  const info = test.info();
  if (info.status !== info.expectedStatus) {
    await info.attach('page', { body: await page.screenshot(), contentType: 'image/png' });
  }
});

test.afterAll(async () => {
  await page.close();
});

const env = (name: string): string => {
  const value = process.env[name];
  if (value === undefined) throw new Error(`${name} is not set: global setup did not run`);
  return value;
};

const column = (name: string) => page.getByRole('region', { name });
const cardIn = (name: string, reference: string) =>
  column(name).getByRole('article', { name: new RegExp(`^${reference} `) });
const move = (reference: string, status: string) =>
  page.getByRole('combobox', { name: `Move ${reference} to` }).selectOption({ label: status });

// The board moves the card before the server answers: leaving the page then would cut the request.
async function saved(action: () => Promise<unknown>) {
  const answer = page.waitForResponse((response) => response.url().endsWith('/status-transitions'));
  await action();
  expect((await answer).ok()).toBe(true);
}

async function register(ticket: { reference: string; subject: string }) {
  await page.goto('/tickets/new');
  await page.getByLabel('EasyVista reference').fill(ticket.reference);
  await page.getByLabel('Priority').selectOption('P3');
  await page.getByLabel('Subject').fill(ticket.subject);
  await page.getByRole('button', { name: 'Register ticket' }).click();
  await expect(page.getByRole('heading', { level: 1, name: ticket.subject })).toBeVisible();
}

test('login: the first sign-in forces a new password and survives a reload', async () => {
  await page.goto('/kanban');
  await expect(page).toHaveURL(/\/login/);

  await page.getByLabel('Username').fill(env('E2E_OWNER_USERNAME'));
  await page.getByLabel('Password').fill(env('E2E_OWNER_PASSWORD'));
  await page.getByRole('button', { name: 'Sign in' }).click();

  await expect(page.getByRole('heading', { name: 'Choose a new password' })).toBeVisible();
  await page.getByLabel('Current password').fill(env('E2E_OWNER_PASSWORD'));
  await page.getByLabel('New password', { exact: true }).fill(env('E2E_OWNER_NEW_PASSWORD'));
  await page.getByLabel('Confirm new password').fill(env('E2E_OWNER_NEW_PASSWORD'));
  await page.getByRole('button', { name: 'Save new password' }).click();
  await expect(page).toHaveURL(/\/kanban/);

  // The access token lives in memory only: a reload signs in again from the refresh cookie.
  await page.reload();
  // No ticket yet: the board shows its empty state, not the columns.
  await expect(page.getByText('No tickets yet')).toBeVisible();
  await expect(page).toHaveURL(/\/kanban/);
});

test('register: a ticket is stored and shows on the board', async () => {
  await register(FIRST);

  await page.goto('/kanban');
  await expect(cardIn('New', FIRST.reference)).toBeVisible();
});

test('kanban move: the new column is kept by the server', async () => {
  await saved(() => move(FIRST.reference, 'In progress'));
  await expect(cardIn('In progress', FIRST.reference)).toBeVisible();

  await page.reload();
  await expect(cardIn('In progress', FIRST.reference)).toBeVisible();
});

test('resolve: the summary is kept in the resolution history', async () => {
  await cardIn('In progress', FIRST.reference)
    .getByRole('link', { name: FIRST.reference })
    .click();
  await page.getByRole('button', { name: 'Resolve', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('Resolution summary').fill('Restarted the print spooler service.');
  await dialog.getByRole('button', { name: 'Resolve ticket' }).click();

  await expect(dialog).toBeHidden();
  await expect(page.getByRole('tab', { name: 'Resolutions' })).toHaveAttribute(
    'aria-selected',
    'true',
  );
  await expect(page.getByText('Restarted the print spooler service.')).toBeVisible();
});

test('similar tickets: a new case points at the resolved one', async () => {
  await register(SECOND);

  const similar = page.getByRole('region', { name: 'Similar resolved tickets' });
  await expect(similar.getByText(FIRST.reference)).toBeVisible();
  await expect(similar.getByRole('link', { name: FIRST.subject })).toBeVisible();
});

test('reopen: the ticket goes back with its reason and is listed as reopened', async () => {
  await page.goto('/kanban');
  await expect(cardIn('Resolved', FIRST.reference)).toBeVisible();

  await move(FIRST.reference, 'Reopened');
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('Reason for reopening').fill('The queue stopped again after an hour.');
  await saved(() => dialog.getByRole('button', { name: 'Reopen ticket' }).click());
  await expect(cardIn('Reopened', FIRST.reference)).toBeVisible();

  await page.goto('/tickets/reopened');
  const reopened = page.getByRole('article', { name: new RegExp(FIRST.reference) });
  await expect(reopened.getByText('Reopened once')).toBeVisible();
  await expect(reopened.getByText('The queue stopped again after an hour.')).toBeVisible();
  await expect(reopened.getByText('Restarted the print spooler service.')).toBeVisible();
});

test('search: a word of the resolution finds the ticket', async () => {
  await page.goto('/search?q=spooler');

  const results = page.getByRole('list', { name: 'Results' });
  // A hit is titled with the ticket's subject; its reference stands beside the link.
  await expect(results.getByRole('link', { name: FIRST.subject }).first()).toBeVisible();
  await expect(results.getByText(FIRST.reference).first()).toBeVisible();
});

test('import: a CSV file is previewed, confirmed and listed', async () => {
  const csv = [
    'Nº do Incidente / Pedido;Data de Criação;Assunto;Prioridade',
    `${IMPORTED.reference};01/12/2026 10:00;${IMPORTED.subject};3`,
  ].join('\r\n');

  await page.goto('/import');
  await page
    .getByLabel(/^File/)
    .setInputFiles({ name: 'tickets.csv', mimeType: 'text/csv', buffer: Buffer.from(csv) });
  await page.getByRole('button', { name: 'Preview' }).click();
  await page.getByRole('button', { name: 'Import 1 ticket' }).click();
  await expect(page.getByText('The import has finished.')).toBeVisible();

  await page.goto('/tickets');
  await expect(page.getByRole('link', { name: IMPORTED.reference })).toBeVisible();
});
