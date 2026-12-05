// Site de documentação do ArchBoard (ADR-029): Docusaurus em pt-BR, diagramas em Mermaid e telas geradas por script
// (npm run capturas em web/archboard-react). Ainda não publicado: url e baseUrl mudam quando o site for juntado ao
// archbase.dev.
import {themes as prismThemes} from 'prism-react-renderer';
import type {Config} from '@docusaurus/types';
import type * as Preset from '@docusaurus/preset-classic';

const config: Config = {
  title: 'ArchBoard',
  tagline: 'Editor e visualizador de painéis de indicadores, multi-tenant desde a base',
  favicon: 'img/favicon.png',
  url: 'https://integrall-tech.github.io',
  baseUrl: '/archboard/',
  organizationName: 'integrall-tech',
  projectName: 'archboard',
  trailingSlash: false,

  onBrokenLinks: 'throw',
  onBrokenAnchors: 'throw',

  i18n: {defaultLocale: 'pt-BR', locales: ['pt-BR']},

  markdown: {
    mermaid: true,
    hooks: {onBrokenMarkdownLinks: 'throw'},
  },

  themes: [
    '@docusaurus/theme-mermaid',
    [
      // Busca local: o índice sai do build, sem serviço externo (ADR-029, item 5).
      '@easyops-cn/docusaurus-search-local',
      {hashed: true, language: ['pt', 'en'], docsRouteBasePath: '/', indexBlog: false, highlightSearchTermsOnTargetPage: true},
    ],
  ],

  presets: [
    [
      'classic',
      {
        docs: {
          sidebarPath: './sidebars.ts',
          routeBasePath: '/',
          editUrl: 'https://github.com/integrall-tech/archboard/edit/develop/site/',
        },
        blog: false,
        theme: {customCss: './src/css/custom.css'},
      } satisfies Preset.Options,
    ],
  ],

  themeConfig: {
    image: 'img/archboard-logo.png',
    navbar: {
      title: 'ArchBoard',
      logo: {alt: 'ArchBoard', src: 'img/logo.png'},
      items: [
        // Navegação por público: quem monta painéis, quem integra e implanta, e a referência.
        {type: 'docSidebar', sidebarId: 'usar', position: 'left', label: 'Usar'},
        {type: 'docSidebar', sidebarId: 'integrar', position: 'left', label: 'Integrar'},
        {type: 'docSidebar', sidebarId: 'referencia', position: 'left', label: 'Referência'},
        {to: '/novidades', label: 'Novidades', position: 'right'},
        {href: 'https://github.com/integrall-tech/archboard', label: 'GitHub', position: 'right'},
      ],
    },
    footer: {
      style: 'dark',
      links: [
        {
          title: 'Documentação',
          items: [
            {label: 'Introdução', to: '/'},
            {label: 'Arquitetura', to: '/conceitos/arquitetura'},
            {label: 'Modo serviço', to: '/integrar/modo-servico'},
          ],
        },
        {
          title: 'Projeto',
          items: [
            {label: 'GitHub', href: 'https://github.com/integrall-tech/archboard'},
            {label: 'Integrall.tech', href: 'https://www.integrall.tech'},
          ],
        },
      ],
      copyright: `Copyright © ${new Date().getFullYear()} IntegrAllTech — ArchBoard, sob a licença Apache-2.0`,
    },
    prism: {theme: prismThemes.github, darkTheme: prismThemes.dracula, additionalLanguages: ['java', 'bash', 'yaml', 'json']},
    mermaid: {theme: {light: 'neutral', dark: 'dark'}},
  } satisfies Preset.ThemeConfig,
};

export default config;
