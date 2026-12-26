import { useState, type FormEvent } from 'react';
import { TICKET_STATUS_META, type TicketStatus } from '@/components/common';
import { Button } from '@/components/ui/button';
import { FormAlert, SelectField } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';
import { errorText, useMapStatuses } from '../api';
import { MAPPABLE_STATUSES } from '../rules';

type Props = { jobId: string; unknownStatuses: readonly string[] };

/** Asks what the file's unknown statuses stand for; they are never guessed. */
export function StatusMappingForm({ jobId, unknownStatuses }: Props) {
  const mapStatuses = useMapStatuses(jobId);
  const [meanings, setMeanings] = useState<ReadonlyMap<string, TicketStatus>>(new Map());

  const mappings = unknownStatuses.flatMap((fileStatus) => {
    const status = meanings.get(fileStatus);
    return status === undefined ? [] : [{ fileStatus, status }];
  });

  const choose = (fileStatus: string, value: string) => {
    const next = new Map(meanings);
    const status = MAPPABLE_STATUSES.find((candidate) => candidate === value);
    if (status === undefined) next.delete(fileStatus);
    else next.set(fileStatus, status);
    setMeanings(next);
  };

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (mappings.length > 0) mapStatuses.mutate(mappings);
  };

  return (
    <form
      onSubmit={submit}
      aria-labelledby="unknown-statuses"
      className="glass-panel flex flex-col gap-4 p-6"
    >
      <div>
        <h3 id="unknown-statuses" className="text-base font-medium text-foreground">
          {tr('What do these statuses mean?')}
        </h3>
        <p className="text-sm text-muted-foreground">
          {tr('Rows with a status that is not known are errors until you say what it stands for.')}
        </p>
      </div>
      {mapStatuses.isError ? <FormAlert>{errorText(mapStatuses.error)}</FormAlert> : null}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {unknownStatuses.map((fileStatus) => (
          <SelectField
            key={fileStatus}
            label={fileStatus}
            value={meanings.get(fileStatus) ?? ''}
            onChange={(event) => choose(fileStatus, event.target.value)}
          >
            <option value="">{tr('Not decided')}</option>
            {MAPPABLE_STATUSES.map((status) => (
              <option key={status} value={status}>
                {tr(TICKET_STATUS_META[status].label)}
              </option>
            ))}
          </SelectField>
        ))}
      </div>
      <div>
        <Button type="submit" disabled={mappings.length === 0 || mapStatuses.isPending}>
          {mapStatuses.isPending ? 'Checking the rows…' : 'Apply and check again'}
        </Button>
      </div>
    </form>
  );
}
