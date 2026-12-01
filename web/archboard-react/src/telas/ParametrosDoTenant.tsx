// Parâmetros do tenant (tarefa 7.4; contrato de telas, `tenant-settings`: `settings-groups` e
// `setting-{chave}`). A tela é gerada do catálogo que o núcleo descreve (`GET /settings`): um controle por
// tipo, com padrão, origem do valor e teto ou piso da instalação. As invariantes de segurança não têm
// chave e por isso não aparecem. Rótulos nos pacotes de idioma; chave nova sem rótulo mostra a própria chave.
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Center, Group, Loader, MultiSelect, NumberInput, Select, Stack, Switch, TagsInput, Text, TextInput, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { SettingInfo } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { Erro } from './Erro';
import { useChrome } from './useChrome';

/** Ordem dos grupos da RFC-005; grupo desconhecido vai para o fim. */
export const GROUP_ORDER = ['dados', 'editor', 'interacoes', 'publicacao'];

/** Valores de lista, mapa e booleano chegam como texto JSON (`SettingValues.display` do núcleo). */
export function parseSettingValue(type: SettingInfo['type'], value: unknown): unknown {
  if (typeof value !== 'string') return value;
  if (type === 'BOOLEAN' || type === 'LIST' || type === 'INTEGER_MAP') {
    try { return JSON.parse(value); } catch { return value; }
  }
  return value;
}

const DURATION = /^\d+(ms|s|m|h|d)$/;
const SIZE = /^\d+(B|KB|MB|GB)$/;

/** Texto do valor para comparar e mostrar o padrão. */
function show(v: unknown): string {
  if (Array.isArray(v)) return v.join(', ');
  if (v && typeof v === 'object') return Object.entries(v).map(([k, x]) => `${k} ${String(x)}`).join(', ');
  return v === null || v === undefined ? '—' : String(v);
}

export function TenantSettings() {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const [load, setLoad] = useState<{ status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; list: SettingInfo[] }>({ status: 'loading' });

  const reload = useCallback(async () => {
    try { setLoad({ status: 'ready', list: await api.listSettings() }); } catch (e) { setLoad({ status: 'error', error: e }); }
  }, [api]);
  useEffect(() => { void reload(); }, [reload]);

  const groups = useMemo(() => {
    if (load.status !== 'ready') return [];
    const by = new Map<string, SettingInfo[]>();
    for (const s of load.list) by.set(s.group, [...(by.get(s.group) ?? []), s]);
    const rank = (g: string) => (GROUP_ORDER.includes(g) ? GROUP_ORDER.indexOf(g) : GROUP_ORDER.length);
    return [...by.entries()].sort(([a], [b]) => rank(a) - rank(b) || a.localeCompare(b));
  }, [load]);

  let body;
  if (load.status === 'loading') body = <Center p="xl"><Loader aria-label={t('telas.carregando')} /></Center>;
  else if (load.status === 'error') {
    body = <Stack align="center" p="xl" role="alert"><Text size="sm">{problemMessage(load.error, t)}</Text>
      <Button size="xs" variant="default" onClick={() => { setLoad({ status: 'loading' }); void reload(); }}>{t('widget.tentar-de-novo')}</Button></Stack>;
  } else {
    body = (
      <div data-testid="settings-groups" style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(340px, 1fr))', gap: 16, alignItems: 'start' }}>
        {groups.map(([group, items]) => (
          <Stack key={group} gap="sm" p="sm" data-group={group} style={{ border: `1px solid ${chrome.border}`, borderRadius: 8 }}>
            <Title order={3} size="h5">{i18n.has(`parametros.grupo.${group}`) ? t(`parametros.grupo.${group}`) : group}</Title>
            {items.map((s) => (
              <Parametro key={s.key} setting={s} onSaved={(saved) => setLoad((l) => (l.status === 'ready'
                ? { status: 'ready', list: l.list.map((x) => (x.key === saved.key ? saved : x)) } : l))} />
            ))}
          </Stack>
        ))}
      </div>
    );
  }

  return (
    <Stack data-screen="tenant-settings" data-state={load.status} gap="sm" p="md" style={{ ['--mantine-color-dimmed' as string]: chrome.dimmed }}>
      <Title order={2}>{t('parametros.titulo')}</Title>
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('parametros.lead')}</Text>
      {body}
    </Stack>
  );
}

function Parametro({ setting: s, onSaved }: { setting: SettingInfo; onSaved: (s: SettingInfo) => void }) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const strong = useStrongColor();
  const current = parseSettingValue(s.type, s.value);
  const fallback = parseSettingValue(s.type, s.defaultValue);
  const [draft, setDraft] = useState<unknown>(current);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [saved, setSaved] = useState(false);
  useEffect(() => { setDraft(parseSettingValue(s.type, s.value)); }, [s.type, s.value]);

  const label = i18n.has(`parametros.chave.${s.key}`) ? t(`parametros.chave.${s.key}`) : s.key;
  const dirty = JSON.stringify(draft) !== JSON.stringify(current);
  const min = typeof s.minimum === 'number' ? s.minimum : undefined;
  const ceiling = s.limitKind === 'CEILING' && typeof s.limit === 'number' ? s.limit : undefined;
  const floor = s.limitKind === 'FLOOR' && typeof s.limit === 'number' ? s.limit : undefined;
  const local = (() => {
    if (s.type === 'DURATION' && typeof draft === 'string' && !DURATION.test(draft)) return t('parametros.formato-duracao');
    if (s.type === 'SIZE' && typeof draft === 'string' && !SIZE.test(draft)) return t('parametros.formato-tamanho');
    if (s.type === 'INTEGER' && typeof draft === 'number') {
      if (min !== undefined && draft < min) return t('parametros.minimo', { n: min });
      if (ceiling !== undefined && draft > ceiling) return t('parametros.teto', { n: ceiling });
    }
    return null;
  })();
  const id = `setting-input-${s.key}`;

  let control;
  switch (s.type) {
    case 'BOOLEAN':
      control = <Switch id={id} label={draft === true ? t('parametros.ligado') : t('parametros.desligado')} checked={draft === true}
        onChange={(e) => setDraft(e.currentTarget.checked)} />;
      break;
    case 'INTEGER':
      control = <NumberInput id={id} size="xs" min={Math.max(min ?? -Infinity, floor ?? -Infinity)} max={ceiling} allowDecimal={false}
        value={typeof draft === 'number' ? draft : ''} onChange={(v) => setDraft(typeof v === 'number' ? v : draft)} />;
      break;
    case 'ENUM':
      control = <Select id={id} size="xs" allowDeselect={false} value={typeof draft === 'string' ? draft : null} data={s.allowed} onChange={(v) => v && setDraft(v)} />;
      break;
    case 'LIST':
      control = s.allowed.length > 0
        ? <MultiSelect id={id} size="xs" data={s.allowed} value={Array.isArray(draft) ? (draft as string[]) : []} onChange={setDraft} />
        : <TagsInput id={id} size="xs" value={Array.isArray(draft) ? (draft as string[]) : []} onChange={setDraft} />;
      break;
    case 'INTEGER_MAP': {
      const map = (draft && typeof draft === 'object' ? draft : {}) as Record<string, number>;
      control = (
        <Group id={id} gap="xs" grow>
          {Object.entries(map).map(([k, v]) => (
            <NumberInput key={k} size="xs" label={k} min={0} allowDecimal={false} value={v}
              onChange={(x) => typeof x === 'number' && setDraft({ ...map, [k]: x })} />
          ))}
        </Group>
      );
      break;
    }
    default:
      control = <TextInput id={id} size="xs" value={typeof draft === 'string' ? draft : ''} onChange={(e) => setDraft(e.currentTarget.value.trim())} />;
  }

  const origin = s.origin === 'TENANT' ? t('parametros.origem.tenant') : s.origin === 'INSTALLATION' ? t('parametros.origem.instalacao') : t('parametros.origem.padrao');
  const limit = s.limit === null || s.limit === undefined ? null
    : t(s.limitKind === 'FLOOR' ? 'parametros.limite.piso' : 'parametros.limite.teto', { value: show(s.limit) });

  return (
    <Stack gap={4} data-testid={`setting-${s.key}`} data-origin={s.origin}>
      {s.type === 'INTEGER_MAP'
        ? <Text component="div" size="sm" fw={500} id={`${id}-label`}>{label} · <code style={{ fontSize: 12 }}>{s.key}</code></Text>
        : <Text component="label" htmlFor={id} size="sm" fw={500}>{label} · <code style={{ fontSize: 12 }}>{s.key}</code></Text>}
      {control}
      {local && <Text size="xs" c="red.9" role="alert">{local}</Text>}
      <Group gap={6} wrap="wrap">
        <Badge tt="none" size="xs" variant="default" styles={{ root: { background: chrome.hover, color: s.origin === 'TENANT' ? chrome.text : chrome.dimmed } }}>{origin}</Badge>
        {s.origin !== 'CATALOG' && <Text size="xs" style={{ color: chrome.dimmed }}>{t('parametros.padrao', { value: show(fallback) })}</Text>}
        {limit && <Text size="xs" style={{ color: chrome.dimmed }}>· {limit}</Text>}
        {saved && !dirty && <Text size="xs" role="status" style={{ color: chrome.positive }}>{t('parametros.gravado')}</Text>}
      </Group>
      {dirty && (
        <Group gap="xs">
          <Button size="compact-xs" color={strong} autoContrast loading={busy} disabled={local !== null} aria-label={t('parametros.salvar-de', { name: label })}
            onClick={async () => {
              setBusy(true);
              setError(null);
              try { onSaved(await api.saveSetting(s.key, draft)); setSaved(true); } catch (e) { setError(e); } finally { setBusy(false); }
            }}>{t('editor.salvar')}</Button>
          <Button size="compact-xs" variant="default" onClick={() => { setDraft(current); setError(null); }}>{t('parametros.descartar')}</Button>
        </Group>
      )}
      <Erro error={error} />
    </Stack>
  );
}
