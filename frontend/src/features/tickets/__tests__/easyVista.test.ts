import { describe, expect, it } from 'vitest';
import { EASYVISTA_FIELDS } from '../easyVista';

describe('EasyVista fields', () => {
  it('keeps the titles and order of the EasyVista list', () => {
    expect(EASYVISTA_FIELDS.map(({ label }) => label)).toEqual([
      'Requerente',
      'Entidade',
      'Email do Requerente',
      'Técnico de Suporte',
      'Estado do atraso',
      'Número Release',
      'Informação Adicional',
    ]);
  });

  it('reads each value and gives null when the ticket has none', () => {
    const ticket = {
      requesterName: 'Demo User',
      source: {
        requesterEmail: 'demo.user@example.test',
        entityName: 'Demo Entity',
        supportTechnician: null,
        delayState: '4',
        releaseNumber: null,
        additionalInfo: 'Criado novo Evento',
      },
    };
    expect(EASYVISTA_FIELDS.map(({ value }) => value(ticket))).toEqual([
      'Demo User',
      'Demo Entity',
      'demo.user@example.test',
      null,
      '4',
      null,
      'Criado novo Evento',
    ]);
    expect(EASYVISTA_FIELDS.map(({ value }) => value({}))).toEqual(Array(7).fill(null));
  });
});
