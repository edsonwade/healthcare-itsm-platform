import { Download } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { PRIORITY_META, TICKET_STATUS_META } from '@/components/common';
import { Button } from '@/components/ui/button';
import { ModalDialog } from '@/features/knowledge/components/ModalDialog';
import { useCategories } from '@/features/tickets/api';
import { FormAlert, InputField, SelectField } from '@/features/tickets/components/fields';
import { PRIORITY_CODES, SEARCH_MAX, TICKET_STATUSES } from '@/features/tickets/schemas';
import { tr } from '@/lib/i18n';
import { errorText, useExportTickets } from '../api';
import type { ExportRequest } from '../types';

const EVERYTHING: ExportRequest = {
  format: 'xlsx',
  q: '',
  statuses: [],
  priorities: [],
  categoryId: null,
  includeArchived: false,
};

type Props = {
  onClose: () => void;
  onExported: (fileName: string) => void;
};

/** Which tickets to export, and to which kind of file. */
export function ExportDialog({ onClose, onExported }: Props) {
  const [request, setRequest] = useState(EVERYTHING);
  const categories = useCategories();
  const exportTickets = useExportTickets();
  const change = (patch: Partial<ExportRequest>) => setRequest({ ...request, ...patch });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    exportTickets.mutate(request, { onSuccess: onExported });
  };

  return (
    <ModalDialog
      title="Export tickets"
      description="The 13 columns of the EasyVista list. Without filters, every ticket that is not archived is exported."
      pending={exportTickets.isPending}
      onCancel={onClose}
    >
      <form onSubmit={submit} className="flex flex-col gap-4">
        {exportTickets.isError ? <FormAlert>{errorText(exportTickets.error)}</FormAlert> : null}
        <fieldset className="flex flex-wrap gap-4 text-sm">
          <legend className="mb-1.5 text-sm font-medium text-foreground">{tr('File')}</legend>
          {(['xlsx', 'csv'] as const).map((format) => (
            <label key={format} className="inline-flex items-center gap-2">
              <input
                type="radio"
                name="export-format"
                checked={request.format === format}
                onChange={() => change({ format })}
              />
              {format === 'xlsx' ? 'Excel (.xlsx)' : 'CSV'}
            </label>
          ))}
        </fieldset>
        <InputField
          label="Reference or subject contains"
          maxLength={SEARCH_MAX}
          value={request.q}
          onChange={(event) => change({ q: event.target.value })}
        />
        <SelectField
          label="Category"
          value={request.categoryId ?? ''}
          onChange={(event) => change({ categoryId: event.target.value || null })}
        >
          <option value="">{tr('All categories')}</option>
          {(categories.data ?? []).map((category) => (
            <option key={category.id} value={category.id}>
              {category.name}
            </option>
          ))}
        </SelectField>
        <CheckboxGroup
          legend="Status"
          options={TICKET_STATUSES}
          labelOf={(status) => tr(TICKET_STATUS_META[status].label)}
          selected={request.statuses}
          onChange={(statuses) => change({ statuses })}
        />
        <CheckboxGroup
          legend="Priority"
          options={PRIORITY_CODES}
          labelOf={(code) => `${code} ${tr(PRIORITY_META[code].label)}`}
          selected={request.priorities}
          onChange={(priorities) => change({ priorities })}
        />
        {/* A chosen status already says whether archived tickets are wanted. */}
        <label className="inline-flex items-center gap-2 text-sm">
          <input
            type="checkbox"
            checked={request.includeArchived}
            disabled={request.statuses.length > 0}
            onChange={(event) => change({ includeArchived: event.target.checked })}
          />
          {tr('Include archived')}
        </label>
        <p className="text-sm text-muted-foreground">
          {tr(
            'The file holds names and email addresses: keep it safe. Each export is recorded in the audit log.',
          )}
        </p>
        <div className="flex justify-end gap-2">
          <Button variant="ghost" disabled={exportTickets.isPending} onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={exportTickets.isPending}>
            <Download aria-hidden="true" className="size-4" />
            {exportTickets.isPending ? 'Exporting…' : 'Export'}
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}

type CheckboxGroupProps<T extends string> = {
  legend: string;
  options: readonly T[];
  labelOf: (option: T) => string;
  selected: readonly T[];
  onChange: (selected: T[]) => void;
};

function CheckboxGroup<T extends string>({
  legend,
  options,
  labelOf,
  selected,
  onChange,
}: CheckboxGroupProps<T>) {
  return (
    <fieldset className="flex flex-wrap gap-x-4 gap-y-2 text-sm">
      <legend className="mb-1.5 text-sm font-medium text-foreground">{tr(legend)}</legend>
      {options.map((option) => (
        <label key={option} className="inline-flex items-center gap-2">
          <input
            type="checkbox"
            checked={selected.includes(option)}
            onChange={(event) =>
              onChange(
                options.filter((other) =>
                  other === option ? event.target.checked : selected.includes(other),
                ),
              )
            }
          />
          {labelOf(option)}
        </label>
      ))}
    </fieldset>
  );
}
