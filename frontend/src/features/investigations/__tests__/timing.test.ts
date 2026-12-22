import { describe, expect, it } from 'vitest';
import { investigationFixture, sessionFixture } from '@/test/msw/investigationHandlers';
import { formToFields, investigationFormSchema, investigationToForm, TITLE_MAX } from '../schemas';
import { liveTimes } from '../timing';

const RECEIVED = Date.parse('2026-12-21T12:00:00Z');
const later = (seconds: number) => RECEIVED + seconds * 1_000;

describe('liveTimes', () => {
  it('returns the server times when nothing has passed', () => {
    expect(liveTimes(investigationFixture(), RECEIVED, RECEIVED)).toEqual({
      activeSeconds: 1_200,
      elapsedSeconds: 3_600,
    });
  });

  it('grows only the elapsed time while the investigation is paused', () => {
    expect(liveTimes(investigationFixture(), RECEIVED, later(90))).toEqual({
      activeSeconds: 1_200,
      elapsedSeconds: 3_690,
    });
  });

  it('grows both while a session runs, once per running session', () => {
    const one = investigationFixture({
      running: true,
      sessions: [sessionFixture(), sessionFixture({ id: 's2', running: true, stoppedAt: null })],
    });
    expect(liveTimes(one, RECEIVED, later(30))).toEqual({
      activeSeconds: 1_230,
      elapsedSeconds: 3_630,
    });

    const two = investigationFixture({
      running: true,
      sessions: [
        sessionFixture({ id: 's1', running: true, stoppedAt: null }),
        sessionFixture({ id: 's2', running: true, stoppedAt: null }),
      ],
    });
    // Two analysts working at once: active time adds both, elapsed time once.
    expect(liveTimes(two, RECEIVED, later(30))).toEqual({
      activeSeconds: 1_260,
      elapsedSeconds: 3_630,
    });
  });

  it('stays still once completed and before the first session', () => {
    const completed = investigationFixture({
      status: 'COMPLETED',
      completedAt: '2026-12-15T11:00:00Z',
    });
    expect(liveTimes(completed, RECEIVED, later(600))).toEqual({
      activeSeconds: 1_200,
      elapsedSeconds: 3_600,
    });
    const notStarted = investigationFixture({
      startedAt: null,
      activeSeconds: 0,
      elapsedSeconds: 0,
      sessions: [],
    });
    expect(liveTimes(notStarted, RECEIVED, later(600))).toEqual({
      activeSeconds: 0,
      elapsedSeconds: 0,
    });
  });

  it('ignores a clock that went backwards', () => {
    expect(liveTimes(investigationFixture(), RECEIVED, RECEIVED - 5_000)).toEqual({
      activeSeconds: 1_200,
      elapsedSeconds: 3_600,
    });
  });
});

describe('investigation form schema', () => {
  it('requires a title within the backend limit', () => {
    const empty = investigationFormSchema.safeParse(
      investigationToForm(investigationFixture({ title: '  ' })),
    );
    expect(empty.success).toBe(false);
    const long = investigationFormSchema.safeParse(
      investigationToForm(investigationFixture({ title: 'x'.repeat(TITLE_MAX + 1) })),
    );
    expect(long.success).toBe(false);
    expect(
      investigationFormSchema.safeParse(investigationToForm(investigationFixture())).success,
    ).toBe(true);
  });

  it('sends blank text as null and trims the rest', () => {
    expect(
      formToFields({
        title: '  Gateway logs ',
        symptoms: ' drops ',
        notes: '   ',
        findings: '',
        rootCause: 'rekey',
        actionsTaken: '',
      }),
    ).toEqual({
      title: 'Gateway logs',
      symptoms: 'drops',
      notes: null,
      findings: null,
      rootCause: 'rekey',
      actionsTaken: null,
    });
  });

  it('turns stored nulls into empty fields', () => {
    expect(investigationToForm(investigationFixture())).toEqual({
      title: 'Check the VPN gateway logs',
      symptoms: 'Tunnel closes every 60 minutes.',
      notes: '',
      findings: 'Rekey timer set to 3600 s.',
      rootCause: '',
      actionsTaken: '',
    });
  });
});
