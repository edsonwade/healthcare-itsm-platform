import type { TicketSource } from './types';

/** What a list row or a ticket carries of the EasyVista columns that only import fills. */
export type EasyVistaValues = {
  requesterName?: string | null;
  source?: TicketSource | null;
};

export type EasyVistaField = {
  /** The column title of the EasyVista list, as the owner knows it. */
  label: string;
  value: (ticket: EasyVistaValues) => string | null;
};

const field = (label: string, key: keyof TicketSource): EasyVistaField => ({
  label,
  value: (ticket) => ticket.source?.[key] ?? null,
});

export const REQUESTER: EasyVistaField = {
  label: 'Requerente',
  value: (ticket) => ticket.requesterName ?? null,
};
export const ENTITY = field('Entidade', 'entityName');
export const REQUESTER_EMAIL = field('Email do Requerente', 'requesterEmail');
export const SUPPORT_TECHNICIAN = field('Técnico de Suporte', 'supportTechnician');
export const DELAY_STATE = field('Estado do atraso', 'delayState');
export const RELEASE_NUMBER = field('Número Release', 'releaseNumber');
export const ADDITIONAL_INFO = field('Informação Adicional', 'additionalInfo');

/** Every one of them, in the order of the EasyVista list. */
export const EASYVISTA_FIELDS: readonly EasyVistaField[] = [
  REQUESTER,
  ENTITY,
  REQUESTER_EMAIL,
  SUPPORT_TECHNICIAN,
  DELAY_STATE,
  RELEASE_NUMBER,
  ADDITIONAL_INFO,
];
