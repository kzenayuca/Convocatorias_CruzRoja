import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api, useData } from './api';
import { JustificationForm, ReplacementResolution } from './JustificationForms';

vi.mock('./api', () => ({
  api: vi.fn(),
  changed: vi.fn(),
  useData: vi.fn(),
}));

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(useData).mockReturnValue({
    data: [{ id: 'replacement', name: 'Ángela', surnames: 'Pérez' }],
    error: '',
    loading: false,
  });
});

describe('envío de justificaciones', () => {
  it.each([
    [false, 'Presentar justificación'],
    [true, 'Solicitar reemplazo a Jefatura'],
  ])('envía la solicitud sin evidencia cuando reemplazo es %s', async (replacement, label) => {
    render(<MemoryRouter><JustificationForm path="/request" replacement={replacement}/></MemoryRouter>);

    if (replacement) {
      fireEvent.click(screen.getByRole('checkbox', { name: /solicito que jefatura/i }));
      expect(screen.queryByRole('textbox', { name: /nombre completo/i })).not.toBeInTheDocument();
    }
    fireEvent.change(screen.getByRole('textbox', { name: /motivo y sustento/i }), {
      target: { value: 'Compromiso familiar' },
    });
    fireEvent.click(screen.getByRole('button', { name: label }));

    expect(await screen.findByRole('status')).toHaveTextContent('Solicitud enviada a Jefatura');
    const [path, method, body] = vi.mocked(api).mock.calls[0];
    expect([path, method]).toEqual(['/request', 'POST']);
    expect(Array.from((body as FormData).entries())).toEqual([['reason', 'Compromiso familiar']]);
  });
});

describe('resolución de reemplazos', () => {
  it('busca sin tildes y exige verificar a la persona antes de aprobar', async () => {
    render(<ReplacementResolution request={{ id: 'request' }}/>);
    const approve = screen.getByRole('button', { name: 'Asignar reemplazo y aprobar' });
    expect(approve).toBeDisabled();

    fireEvent.change(screen.getByRole('searchbox', { name: /buscar reemplazo/i }), {
      target: { value: 'angela perez' },
    });
    fireEvent.change(screen.getByRole('combobox', { name: /reemplazo que asignará/i }), {
      target: { value: 'replacement' },
    });
    expect(approve).toBeDisabled();
    fireEvent.click(screen.getByRole('checkbox', { name: /he verificado/i }));
    fireEvent.change(screen.getByRole('textbox', { name: /motivo obligatorio/i }), {
      target: { value: 'Cumple los requisitos' },
    });
    fireEvent.click(approve);

    await waitFor(() => expect(api).toHaveBeenCalledWith('/justifications/request/replacement-resolution', 'POST', {
      approved: true,
      comment: 'Cumple los requisitos',
      replacementUserId: 'replacement',
      requirementsVerified: true,
    }));
  });

  it('permite rechazar sin asignar un reemplazo', async () => {
    render(<ReplacementResolution request={{ id: 'request' }}/>);
    fireEvent.change(screen.getByRole('combobox', { name: 'Decisión' }), {
      target: { value: 'RECHAZAR' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /motivo obligatorio/i }), {
      target: { value: 'Solicitud improcedente' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Rechazar solicitud' }));

    await waitFor(() => expect(api).toHaveBeenCalledWith('/justifications/request/replacement-resolution', 'POST', {
      approved: false,
      comment: 'Solicitud improcedente',
      replacementUserId: null,
      requirementsVerified: false,
    }));
  });
});
