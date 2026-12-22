import { z } from 'zod';
import type { Investigation, InvestigationFields } from './types';

/** Limits of the backend `RecordInvestigationRequest` / `UpdateInvestigationRequest`. */
export const TITLE_MAX = 255;
export const TEXT_MAX = 20_000;

const text = z.string().max(TEXT_MAX, `Use at most ${TEXT_MAX.toLocaleString('en')} characters.`);

export const investigationFormSchema = z.object({
  title: z
    .string()
    .trim()
    .min(1, 'This field is required.')
    .max(TITLE_MAX, `Use at most ${TITLE_MAX} characters.`),
  symptoms: text,
  notes: text,
  findings: text,
  rootCause: text,
  actionsTaken: text,
});

export type InvestigationFormValues = z.infer<typeof investigationFormSchema>;

/** The form fields in display order, with their labels (Doc §3.5). */
export const TEXT_FIELDS: readonly {
  name: Exclude<keyof InvestigationFormValues, 'title'>;
  label: string;
}[] = [
  { name: 'symptoms', label: 'Symptoms' },
  { name: 'notes', label: 'Notes' },
  { name: 'findings', label: 'Findings' },
  { name: 'rootCause', label: 'Root cause' },
  { name: 'actionsTaken', label: 'Actions taken' },
];

export const FORM_FIELDS = ['title', ...TEXT_FIELDS.map((field) => field.name)] as const;

export const EMPTY_INVESTIGATION_FORM: InvestigationFormValues = {
  title: '',
  symptoms: '',
  notes: '',
  findings: '',
  rootCause: '',
  actionsTaken: '',
};

/** Form values of a stored investigation (null text becomes an empty field). */
export function investigationToForm(investigation: Investigation): InvestigationFormValues {
  return {
    title: investigation.title,
    symptoms: investigation.symptoms ?? '',
    notes: investigation.notes ?? '',
    findings: investigation.findings ?? '',
    rootCause: investigation.rootCause ?? '',
    actionsTaken: investigation.actionsTaken ?? '',
  };
}

/** Request fields of the form: trimmed, and blank text sent as null. */
export function formToFields(values: InvestigationFormValues): InvestigationFields {
  const optional = (value: string) => (value.trim() === '' ? null : value.trim());
  return {
    title: values.title.trim(),
    symptoms: optional(values.symptoms),
    notes: optional(values.notes),
    findings: optional(values.findings),
    rootCause: optional(values.rootCause),
    actionsTaken: optional(values.actionsTaken),
  };
}
