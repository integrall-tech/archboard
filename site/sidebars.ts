import type {SidebarsConfig} from '@docusaurus/plugin-content-docs';

/**
 * Navegação por público (ADR-029):
 *  - usar:       quem monta, publica e acompanha painéis;
 *  - integrar:   quem embarca o ArchBoard num produto ou implanta o modo serviço;
 *  - referencia: parâmetros, API e decisões.
 */
const sidebars: SidebarsConfig = {
  usar: [
    'intro',
    {
      type: 'category',
      label: 'Conceitos',
      collapsed: false,
      items: ['conceitos/arquitetura', 'conceitos/multi-tenant-e-escopo', 'conceitos/painel'],
    },
    {
      type: 'category',
      label: 'Montar painéis',
      collapsed: false,
      items: ['usar/editor', 'usar/widgets', 'usar/datasets-e-conexoes', 'usar/blueprint', 'usar/assistente-de-ia',
        'usar/publicacao-e-telao', 'usar/templates-e-pacotes'],
    },
    'novidades',
  ],
  integrar: [
    'integrar/visao-geral',
    'integrar/embarcar-o-starter',
    'integrar/modo-servico',
    'integrar/incorporacao-por-iframe',
    'integrar/envio-agendado',
    'integrar/seguranca',
  ],
  referencia: ['referencia/api', 'referencia/decisoes'],
};

export default sidebars;
