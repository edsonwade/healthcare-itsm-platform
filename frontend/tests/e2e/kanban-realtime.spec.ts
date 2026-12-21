import { expect, test, type Page } from '@playwright/test';

const column = (page: Page, name: string) => page.getByRole('region', { name });
const card = (page: Page, reference: string) =>
  page.getByRole('article', { name: new RegExp(`^${reference} `) });

test('a move in one tab shows in the second tab within 2 s', async ({ context }) => {
  const first = await context.newPage();
  const second = await context.newPage();
  await first.goto('/kanban');
  await second.goto('/kanban');

  for (const page of [first, second]) {
    await expect(card(page, 'EV-1')).toBeVisible();
    await expect(page.getByText('Live', { exact: true })).toBeVisible();
    await expect(column(page, 'New').getByRole('article')).toHaveCount(1);
  }

  await first.getByRole('combobox', { name: 'Move EV-1 to' }).selectOption({ label: 'To do' });
  await expect(column(first, 'To do').getByRole('article', { name: /^EV-1 / })).toBeVisible();

  const movedAt = Date.now();
  await expect(column(second, 'To do').getByRole('article', { name: /^EV-1 / })).toBeVisible({
    timeout: 2_000,
  });
  const elapsed = Date.now() - movedAt;
  await expect(column(second, 'New').getByRole('article')).toHaveCount(0);
  console.log(`Second tab showed the move after ${elapsed} ms`);
  expect(elapsed).toBeLessThan(2_000);
});
