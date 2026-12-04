// Aplicação web do modo serviço (ADR-027, itens 3 e 6): login OIDC e as telas do pacote React, só pelo que ele
// exporta. O telão por link fica em telao.html, sem login.
import { useEffect, useMemo, useState } from 'react';
import { AppShell, Button, Center, Group, Loader, NavLink, Stack, Text, Title } from '@mantine/core';
import {
  ArchBoardProvider, DashboardEditor, DashboardList, DashboardViewer, DatasetCatalog, TemplateGallery, TenantSettings, UserRoles, useTranslator,
} from '@archbase/archboard-react';
import type { User } from 'oidc-client-ts';
import { carregarConfiguracao, criarSessao, entrar, type ConfiguracaoDoServidor, type Sessao } from './autenticacao';
import { hrefDe, lerRota, TELAS_DO_MENU, type Rota } from './rotas';
import { MENSAGENS, idiomaDoNavegador } from './mensagens';

type Estado =
  | { fase: 'carregando' }
  | { fase: 'erro'; codigo: 'config' | 'oidc' | 'login' }
  | { fase: 'pronto'; cfg: ConfiguracaoDoServidor; sessao: Sessao; usuario: User };

export interface AppProps {
  /** Injeções para os testes. */
  carregar?: () => Promise<ConfiguracaoDoServidor>;
  sessao?: (cfg: ConfiguracaoDoServidor) => Sessao;
  locale?: string;
}

// Funções estáveis: um padrão novo a cada render faria o efeito de login rodar de novo.
const sessaoPadrao = (c: ConfiguracaoDoServidor) => criarSessao(c);

export function App({ carregar = carregarConfiguracao, sessao = sessaoPadrao, locale = idiomaDoNavegador() }: AppProps) {
  const [estado, setEstado] = useState<Estado>({ fase: 'carregando' });
  useEffect(() => {
    let vivo = true;
    (async () => {
      let cfg: ConfiguracaoDoServidor;
      try { cfg = await carregar(); } catch { if (vivo) setEstado({ fase: 'erro', codigo: 'config' }); return; }
      let s: Sessao;
      try { s = sessao(cfg); } catch { if (vivo) setEstado({ fase: 'erro', codigo: 'oidc' }); return; }
      try {
        const u = await entrar(s);
        if (vivo && u) setEstado({ fase: 'pronto', cfg, sessao: s, usuario: u });
      } catch {
        if (vivo) setEstado({ fase: 'erro', codigo: 'login' });
      }
    })();
    return () => { vivo = false; };
  }, [carregar, sessao]);

  if (estado.fase !== 'pronto') {
    // Antes do login não há provider: as mensagens vêm direto dos pacotes da aplicação.
    const m = MENSAGENS[locale] ?? MENSAGENS['pt-BR']!;
    return (
      <Center h="100vh" data-app-state={estado.fase}>
        {estado.fase === 'carregando'
          ? <Loader aria-label={m['app.carregando']} />
          : <Text role="alert">{m[`app.erro.${estado.codigo}`]}</Text>}
      </Center>
    );
  }
  const s = estado.sessao;
  // O token mais recente a cada chamada: a biblioteca renova em silêncio.
  const getToken = async () => (await s.getUser())?.access_token ?? null;
  return (
    <ArchBoardProvider baseUrl={estado.cfg.apiBaseUrl} getToken={getToken} locale={locale} messages={MENSAGENS}>
      <Casca usuario={estado.usuario} onSair={() => void s.signoutRedirect()} />
    </ArchBoardProvider>
  );
}

function useRota(): [Rota, (r: Rota) => void] {
  const [hash, setHash] = useState(window.location.hash);
  useEffect(() => {
    const ouvir = () => setHash(window.location.hash);
    window.addEventListener('hashchange', ouvir);
    return () => window.removeEventListener('hashchange', ouvir);
  }, []);
  const rota = useMemo(() => lerRota(hash), [hash]);
  return [rota, (r) => { window.location.hash = hrefDe(r); }];
}

function Casca({ usuario, onSair }: { usuario: User; onSair: () => void }) {
  const t = useTranslator().t;
  const [rota, ir] = useRota();
  const nome = (usuario.profile.name as string | undefined) ?? (usuario.profile.preferred_username as string | undefined) ?? usuario.profile.sub;
  const telao = (token: string) => `${window.location.origin}/telao.html#t=${encodeURIComponent(token)}`;
  // O editor ocupa a tela: sem o menu.
  if (rota.tela === 'editor') {
    return <div data-app-route="editor" style={{ height: '100vh' }}><DashboardEditor dashboardId={rota.id} onExit={() => ir({ tela: 'paineis' })} displayUrl={telao} /></div>;
  }
  return (
    <AppShell header={{ height: 52 }} navbar={{ width: 220, breakpoint: 'sm' }} padding={0}>
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between">
          <Title order={1} size="h4">ArchBoard</Title>
          <Group gap="sm">
            <Text size="sm" data-testid="app-user">{nome}</Text>
            <Button size="xs" variant="default" onClick={onSair}>{t('app.sair')}</Button>
          </Group>
        </Group>
      </AppShell.Header>
      <AppShell.Navbar p="xs" aria-label={t('app.menu')}>
        <Stack gap={2}>
          {TELAS_DO_MENU.map((tela) => (
            <NavLink key={tela} href={hrefDe({ tela } as Rota)} label={t(`app.menu.${tela}`)} active={rota.tela === tela}
              aria-current={rota.tela === tela ? 'page' : undefined} />
          ))}
        </Stack>
      </AppShell.Navbar>
      <AppShell.Main data-app-route={rota.tela}>
        {rota.tela === 'paineis' && <DashboardList onOpen={(id) => ir({ tela: 'editor', id })} onTemplates={() => ir({ tela: 'templates' })} />}
        {rota.tela === 'templates' && <TemplateGallery onOpen={(id) => ir({ tela: 'editor', id })} />}
        {rota.tela === 'datasets' && <DatasetCatalog />}
        {rota.tela === 'parametros' && <TenantSettings />}
        {rota.tela === 'usuarios' && <UserRoles />}
        {rota.tela === 'publicacao' && <DashboardViewer releaseId={rota.id} />}
      </AppShell.Main>
    </AppShell>
  );
}
