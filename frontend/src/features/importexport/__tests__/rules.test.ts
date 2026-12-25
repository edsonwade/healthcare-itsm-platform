import { describe, expect, it } from 'vitest';
import { importJobFixture, importRowFixture } from '@/test/msw/importHandlers';
import {
  changesText,
  exportParams,
  fileProblem,
  MAPPABLE_STATUSES,
  MAX_FILE_BYTES,
  ticketsToWrite,
} from '../rules';

const file = (name: string, size: number) => {
  const result = new File(['x'], name);
  Object.defineProperty(result, 'size', { value: size });
  return result;
};

describe('import and export rules', () => {
  it('accepts the three kinds of file up to 10 MB', () => {
    expect(fileProblem(file('a.csv', 1))).toBeNull();
    expect(fileProblem(file('A.XLSX', MAX_FILE_BYTES))).toBeNull();
    expect(fileProblem(file('a.json', 1))).toBeNull();
    expect(fileProblem(file('a.xls', 1))).toContain('Excel (.xlsx)');
    expect(fileProblem(file('a.csv', 0))).toContain('empty');
    expect(fileProblem(file('a.csv', MAX_FILE_BYTES + 1))).toContain('10 MB');
  });

  it('counts existing tickets only when they are to be updated', () => {
    const job = importJobFixture();
    expect(ticketsToWrite(job, 'SKIP')).toBe(3);
    expect(ticketsToWrite(job, 'UPDATE')).toBe(5);
  });

  it('never offers ARCHIVED as the meaning of a file status', () => {
    expect(MAPPABLE_STATUSES).toHaveLength(6);
    expect(MAPPABLE_STATUSES).not.toContain('ARCHIVED');
  });

  it('names the changed fields', () => {
    expect(changesText(importRowFixture())).toBeNull();
    expect(changesText(importRowFixture({ changedFields: ['priorityCode', 'status'] }))).toBe(
      'Changes: priority, status.',
    );
  });

  it('sends only the export filters in use', () => {
    const none = {
      format: 'csv',
      q: ' ',
      statuses: [],
      priorities: [],
      categoryId: null,
      includeArchived: false,
    } as const;
    expect(exportParams({ ...none, statuses: [], priorities: [] }, 'UTC').toString()).toBe(
      'format=csv&timeZone=UTC',
    );
    expect(
      exportParams(
        {
          format: 'xlsx',
          q: ' vpn ',
          statuses: ['NEW', 'RESOLVED'],
          priorities: ['P1'],
          categoryId: 'c1',
          includeArchived: true,
        },
        'UTC',
      ).toString(),
    ).toBe(
      'format=xlsx&timeZone=UTC&q=vpn&status=NEW&status=RESOLVED&priority=P1&categoryId=c1&includeArchived=true',
    );
  });
});
