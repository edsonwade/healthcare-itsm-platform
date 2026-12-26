import { CircleCheck, CircleDot, Pencil } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Button } from '@/components/ui/button';
import { FormAlert } from '@/features/tickets/components/fields';
import { formatDateTime } from '@/lib/time';
import { tr } from '@/lib/i18n';
import { isApiError } from '@/lib/api/apiError';
import { useCompleteInvestigation, useSessionAction, useUpdateInvestigation } from '../api';
import { investigationToForm, TEXT_FIELDS } from '../schemas';
import type { Investigation, InvestigationSession } from '../types';
import { CompleteDialog } from './CompleteDialog';
import { InvestigationForm } from './InvestigationForm';
import { SessionTimer, type MySession } from './SessionTimer';

const errorText = (error: unknown, fallback: string) =>
  isApiError(error) ? (error.detail ?? error.title) : fallback;

export type InvestigationListProps = {
  investigations: readonly Investigation[];
  /** When the list was received (query `dataUpdatedAt`), for the local timer ticks. */
  receivedAt: number;
  /** The signed-in user's running session, on any investigation. */
  currentSession: InvestigationSession | null;
  canWrite: boolean;
  timeZone: string;
};

/** The ticket's investigations, oldest first (Doc §3.5), each with its session timer. */
export function InvestigationList({
  investigations,
  receivedAt,
  currentSession,
  canWrite,
  timeZone,
}: InvestigationListProps) {
  return (
    <ol className="flex flex-col gap-4" aria-label="Investigations">
      {investigations.map((investigation) => (
        <li key={investigation.id}>
          <InvestigationCard
            investigation={investigation}
            receivedAt={receivedAt}
            mySession={
              currentSession === null
                ? 'none'
                : currentSession.investigationId === investigation.id
                  ? 'here'
                  : 'elsewhere'
            }
            canWrite={canWrite}
            timeZone={timeZone}
          />
        </li>
      ))}
    </ol>
  );
}

function StatusLabel({ investigation }: { investigation: Investigation }) {
  const completed = investigation.status === 'COMPLETED';
  const Icon = completed ? CircleCheck : CircleDot;
  return (
    <span className="inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs font-medium text-foreground">
      <Icon aria-hidden="true" className="size-3.5" />
      {tr(completed ? 'Completed' : 'Open')}
    </span>
  );
}

function Detail({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-xs font-medium text-muted-foreground">{tr(label)}</dt>
      <dd className="whitespace-pre-wrap break-words text-sm text-foreground">{children}</dd>
    </div>
  );
}

type CardProps = {
  investigation: Investigation;
  receivedAt: number;
  mySession: MySession;
  canWrite: boolean;
  timeZone: string;
};

function InvestigationCard({
  investigation,
  receivedAt,
  mySession,
  canWrite,
  timeZone,
}: CardProps) {
  // The version the edit started from: a change saved meanwhile by someone else answers 409.
  const [editingVersion, setEditingVersion] = useState<number | null>(null);
  const [completing, setCompleting] = useState(false);
  const update = useUpdateInvestigation(investigation.id);
  const complete = useCompleteInvestigation(investigation.id);
  const session = useSessionAction(investigation.id);
  const open = investigation.status === 'OPEN';
  const headingId = `investigation-${investigation.id}`;

  if (editingVersion !== null) {
    return (
      <InvestigationForm
        label={`${tr('Edit')} ${investigation.title}`}
        defaultValues={investigationToForm(investigation)}
        submitLabel="Save changes"
        onSave={async (fields) => {
          await update.mutateAsync({ ...fields, version: editingVersion });
          setEditingVersion(null);
        }}
        onCancel={() => setEditingVersion(null)}
      />
    );
  }

  const filled = TEXT_FIELDS.filter((field) => (investigation[field.name] ?? '') !== '');

  return (
    <article aria-labelledby={headingId} className="glass-panel flex flex-col gap-4 p-4">
      <header className="flex flex-col gap-2 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0">
          <h2 id={headingId} className="break-words text-base font-medium text-foreground">
            {investigation.title}
          </h2>
          <p className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
            <StatusLabel investigation={investigation} />
            <span>
              {tr('Recorded by')} {investigation.createdBy} ·{' '}
              <time dateTime={investigation.createdAt}>
                {formatDateTime(investigation.createdAt, timeZone)}
              </time>
            </span>
            {investigation.completedAt !== null ? (
              <span>
                · {tr('Completed')}{' '}
                <time dateTime={investigation.completedAt}>
                  {formatDateTime(investigation.completedAt, timeZone)}
                </time>
              </span>
            ) : null}
          </p>
        </div>
        {canWrite && open ? (
          <div className="flex shrink-0 gap-2">
            <Button
              size="sm"
              variant="ghost"
              aria-label={`${tr('Edit')} ${investigation.title}`}
              onClick={() => setEditingVersion(investigation.version)}
            >
              <Pencil aria-hidden="true" className="size-4" />
              Edit
            </Button>
            <Button
              size="sm"
              aria-label={`${tr('Complete')} ${investigation.title}`}
              onClick={() => {
                complete.reset();
                setCompleting(true);
              }}
            >
              <CircleCheck aria-hidden="true" className="size-4" />
              Complete
            </Button>
          </div>
        ) : null}
      </header>

      <SessionTimer
        investigation={investigation}
        receivedAt={receivedAt}
        mySession={mySession}
        canAct={canWrite}
        pending={session.isPending}
        onAction={(action) => session.mutate(action)}
      />
      {session.isError ? (
        <FormAlert>
          {errorText(session.error, 'The session could not be changed. Try again.')}
        </FormAlert>
      ) : null}

      {filled.length > 0 ? (
        <dl className="grid gap-3 lg:grid-cols-2">
          {filled.map((field) => (
            <Detail key={field.name} label={field.label}>
              {investigation[field.name]}
            </Detail>
          ))}
        </dl>
      ) : (
        <p className="text-sm text-muted-foreground">{tr('No symptoms, notes or findings yet.')}</p>
      )}

      {completing ? (
        <CompleteDialog
          title={investigation.title}
          running={investigation.running}
          pending={complete.isPending}
          error={
            complete.isError
              ? errorText(complete.error, 'The investigation could not be completed. Try again.')
              : null
          }
          onConfirm={() =>
            complete.mutate(investigation.version, { onSuccess: () => setCompleting(false) })
          }
          onCancel={() => setCompleting(false)}
        />
      ) : null}
    </article>
  );
}
