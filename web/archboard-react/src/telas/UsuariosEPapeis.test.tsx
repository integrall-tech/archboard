import { describe, expect, it } from 'vitest';
import { act, render, screen, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { UserRoles } from './UsuariosEPapeis';

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };

describe('usuários e papéis (ADR-027, item 6)', () => {
  it('mostra o escopo resolvido, os papéis do usuário e os que o ArchBoard reconhece', async () => {
    const fetch = (async () => new Response(JSON.stringify({
      tenantId: 't1', userId: 'ana', roles: ['DASH_AUTHOR'], unrecognizedRoles: ['erp-vendas'], attributes: { filial: 'Londrina', vendedorId: 42 },
      recognizedRoles: ['DASH_VIEWER', 'DASH_AUTHOR', 'DASH_PUBLISHER', 'DATASET_ADMIN', 'DASH_ADMIN', 'PLATFORM_ADMIN'],
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })) as typeof globalThis.fetch;
    render(<MantineProvider><ArchBoardProvider baseUrl="/api" locale="pt-BR" fetch={fetch}><UserRoles /></ArchBoardProvider></MantineProvider>);
    await espera();
    const me = screen.getByTestId('me');
    expect(me.textContent).toContain('ana');
    expect(me.textContent).toContain('t1');
    expect(me.textContent).toContain('erp-vendas');
    expect(me.textContent).toContain('filial = Londrina · vendedorId = 42');
    const autor = within(screen.getByTestId('roles-table')).getAllByRole('row').find((r) => r.getAttribute('data-role') === 'DASH_AUTHOR')!;
    expect(autor.textContent).toContain('Criar e editar painéis');
    expect(autor.textContent).toContain('Sim');
    const admin = document.querySelector('[data-role="DASH_ADMIN"]')!;
    expect(admin.textContent).toContain('—');
  });
});
